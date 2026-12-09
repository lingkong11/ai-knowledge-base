package com.ai.kb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
import com.ai.kb.entity.ChatStatistics;
import com.ai.kb.repository.ChatMessageRepository;
import com.ai.kb.repository.ChatSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.*;

/**
 * RAG Service - Retrieval Augmented Generation
 *
 * Process:
 * 1. User question -> Vector search for relevant document chunks
 * 2. Build Prompt (question + context)
 * 3. Call LLM to generate answer
 * 4. Return answer + source references
 */
@Slf4j
@Service
public class RAGService {

    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final EmbeddingService embeddingService;
    private final StatisticsService statisticsService;
    private final ModelConfigService modelConfigService;
    private final RestTemplate restTemplate;
    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${llm.temperature:0.7}")
    private double temperature;

    @Value("${llm.max_tokens:2000}")
    private int maxTokens;

    private String llmApiUrl() { return modelConfigService.current().getLlmApiUrl(); }
    private String llmApiKey() { return modelConfigService.llmKey(); }
    private String llmModel() { return modelConfigService.current().getLlmModel(); }
    private String llmProvider() { return modelConfigService.current().getLlmProvider(); }

    @Value("${rag.top-k:5}")
    private int topK;

    @Value("${rag.max-context-length:4000}")
    private int maxContextLength;

    public RAGService(ChatSessionRepository sessionRepository,
                      ChatMessageRepository messageRepository,
                      EmbeddingService embeddingService,
                      StatisticsService statisticsService,
                      ModelConfigService modelConfigService) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.embeddingService = embeddingService;
        this.statisticsService = statisticsService;
        this.modelConfigService = modelConfigService;
        this.restTemplate = new RestTemplate();
        this.webClient = WebClient.builder()
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    // ═══════════════════════════════════════════════════════════════════
    // Stream Callback Interface
    // ═══════════════════════════════════════════════════════════════════
    
    /**
     * 流式回调接口
     */
    public interface StreamCallback {
        void onStart(String messageId, String sessionId);
        void onSources(List<Map<String, Object>> sources);
        void onChunk(String text);
        void onDone(String messageId, int promptTokens, int completionTokens);
        void onError(String code, String message);
    }

    /**
     * 流式知识问答
     */
    public void streamQuery(UUID sessionId, String question, StreamCallback callback) {
        ChatSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new RuntimeException("Session not found: " + sessionId));
        String messageId = UUID.randomUUID().toString();
        log.info("[SSE] streamQuery start - session:{} message:{}", sessionId, messageId);

        try {
            callback.onStart(messageId, sessionId.toString());
            List<Map<String, Object>> searchResults = embeddingService.search(
                session.getKnowledgeBaseId(), question, topK);
            emitSources(callback, searchResults);

            String prompt = buildPrompt(question, buildContext(searchResults));
            StringBuilder answer = new StringBuilder();
            streamGenerateAnswer(prompt, chunk -> {
                answer.append(chunk);
                callback.onChunk(chunk);
            });

            callback.onDone(messageId, 0, 0);
            persistTurn(session, question, answer.toString(), searchResults);
        } catch (Exception e) {
            log.error("[SSE] streamQuery error: {}", e.getMessage(), e);
            callback.onError("STREAM_ERROR", e.getMessage() == null ? "生成失败" : e.getMessage());
        }
    }

    /** 来源明细：契约要求携带完整数组，不再只发数量。 */
    private void emitSources(StreamCallback callback, List<Map<String, Object>> results) {
        List<Map<String, Object>> sources = new ArrayList<>();
        for (Map<String, Object> r : results) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", r.get("id"));
            item.put("documentId", r.get("documentId") != null ? r.get("documentId") : r.get("id"));
            item.put("fileName", r.get("fileName") != null ? r.get("fileName") : "未知文档");
            item.put("score", r.getOrDefault("score", 0.0));
            item.put("excerpt", truncateContent((String) r.get("content"), 200));
            sources.add(item);
        }
        callback.onSources(sources);
    }

    /** 流式完成后落库，失败只记日志不影响已发出的流。 */
    private void persistTurn(ChatSession session, String question, String answer,
                             List<Map<String, Object>> sources) {
        try {
            ChatMessage userMessage = new ChatMessage();
            userMessage.setSessionId(session.getId());
            userMessage.setRole("USER");
            userMessage.setContent(question);
            messageRepository.save(userMessage);

            ChatMessage assistantMessage = new ChatMessage();
            assistantMessage.setSessionId(session.getId());
            assistantMessage.setRole("ASSISTANT");
            assistantMessage.setContent(answer);
            assistantMessage.setSources(buildSourcesJson(sources));
            messageRepository.save(assistantMessage);

            session.setMessageCount(session.getMessageCount() + 2);
            session.setUpdatedAt(LocalDateTime.now());
            sessionRepository.save(session);
            recordStatistics(session, question, answer, sources);
        } catch (Exception e) {
            log.warn("[SSE] 落库失败: {}", e.getMessage());
        }
    }

    /**
     * 流式生成答案（逐字返回）
     */
    @FunctionalInterface
    private interface ChunkConsumer { void accept(String chunk); }

    /** 首字节延迟取决于是否先取全文：此实现逐 delta 回调，失败才降级同步。 */
    private void streamGenerateAnswer(String prompt, ChunkConsumer consumer) {
        if (llmApiKey().isEmpty()) {
            String demo = "您好！我是 AI 知识库助手。\n\n当前为演示模式：未配置 LLM API 密钥，"
                    + "回答为模拟内容。请在「模型与配置」中切换 DeepSeek 或百炼以启用真实问答。";
            for (int i = 0; i < demo.length(); i++) {
                consumer.accept(String.valueOf(demo.charAt(i)));
                try { Thread.sleep(12); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
            }
            return;
        }

        Map<String, Object> body = new HashMap<>();
        body.put("model", llmModel());
        body.put("messages", List.of(
                Map.of("role", "system", "content", "You are a professional knowledge base assistant."),
                Map.of("role", "user", "content", prompt)));
        body.put("temperature", temperature);
        body.put("max_tokens", maxTokens);
        body.put("stream", true);

        StringBuilder sseBuffer = new StringBuilder();
        try {
            Flux<String> lines = webClient.post()
                    .uri(llmApiUrl())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + llmApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .bodyValue(body)
                    .retrieve()
                    .onStatus(status -> status.is4xxClientError() || status.is5xxServerError(),
                            resp -> resp.bodyToMono(String.class).defaultIfEmpty("")
                                    .map(msg -> new IllegalStateException("LLM 上游错误 " + resp.statusCode() + ": " + msg)))
                    .bodyToFlux(String.class);

            for (String line : lines.toIterable()) {
                if (line == null || line.isBlank()) continue;
                String trimmed = line.trim();
                if (trimmed.startsWith("data:")) {
                    sseBuffer.append(trimmed.substring(5).trim());
                } else if (trimmed.startsWith("{")) {
                    sseBuffer.append(trimmed);
                } else {
                    continue;
                }
                String payload = sseBuffer.toString().trim();
                if (payload.isEmpty()) continue;
                if ("[DONE]".equals(payload)) { sseBuffer.setLength(0); break; }
                String delta = extractDelta(payload);
                if (delta != null && !delta.isEmpty()) consumer.accept(delta);
                sseBuffer.setLength(0);
            }
        } catch (Exception e) {
            log.warn("[SSE] WebClient 流式调用失败，降级为同步: {}", e.getMessage());
            String answer = generateAnswer(prompt);
            for (int i = 0; i < answer.length(); i++) {
                consumer.accept(String.valueOf(answer.charAt(i)));
            }
        }
    }

    /** 解析 OpenAI/DeepSeek/百炼兼容的 SSE delta 内容。 */
    private String extractDelta(String payload) {
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode choices = root.get("choices");
            if (choices == null || !choices.isArray() || choices.isEmpty()) return null;
            JsonNode delta = choices.get(0).get("delta");
            if (delta == null) {
                JsonNode message = choices.get(0).get("message");
                return message != null && message.has("content") ? message.get("content").asText() : null;
            }
            return delta.has("content") ? delta.get("content").asText() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Knowledge Q&A
     */
    @Transactional
    public ChatMessage query(UUID sessionId, String question) {
        ChatSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new RuntimeException("Session not found: " + sessionId));

        log.info("[timestamp:{}] [stage:Service] [task:knowledge-qa] [action:query] - session:{} question:{}",
            System.currentTimeMillis(), sessionId, question.substring(0, Math.min(50, question.length())));

        // 1. Save user question
        ChatMessage userMessage = new ChatMessage();
        userMessage.setSessionId(sessionId);
        userMessage.setRole("USER");
        userMessage.setContent(question);
        messageRepository.save(userMessage);

        // 2. Vector search for relevant documents
        List<Map<String, Object>> searchResults = embeddingService.search(
            session.getKnowledgeBaseId(), question, topK);

        // 3. Build context
        String context = buildContext(searchResults);

        // 4. Build prompt
        String prompt = buildPrompt(question, context);

        // 5. Call LLM to generate answer
        String answer = generateAnswer(prompt);

        // 6. Save AI answer
        ChatMessage assistantMessage = new ChatMessage();
        assistantMessage.setSessionId(sessionId);
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContent(answer);
        assistantMessage.setSources(buildSourcesJson(searchResults));
        messageRepository.save(assistantMessage);

        // 7. Update session
        session.setMessageCount(session.getMessageCount() + 2);
        session.setUpdatedAt(LocalDateTime.now());
        sessionRepository.save(session);

        // 8. Record statistics
        recordStatistics(session, question, answer, searchResults);

        log.info("[timestamp:{}] [stage:Service] [task:knowledge-qa] [action:complete] - session:{} answer length:{} source count:{}",
            System.currentTimeMillis(), sessionId, answer.length(), searchResults.size());

        return assistantMessage;
    }

    /**
     * Record chat statistics
     */
    private void recordStatistics(ChatSession session, String question, String answer, 
                                  List<Map<String, Object>> sources) {
        try {
            ChatStatistics stats = new ChatStatistics();
            stats.setUserId(session.getUserId());
            stats.setKnowledgeBaseId(session.getKnowledgeBaseId());
            stats.setQuestion(question);
            stats.setAnswer(answer);
            stats.setIsAnswered(!sources.isEmpty());
            
            // Extract document IDs from sources
            List<String> docIds = sources.stream()
                .map(s -> (String) s.get("documentId"))
                .distinct()
                .toList();
            stats.setSourceDocumentIds(objectMapper.writeValueAsString(docIds));
            
            statisticsService.recordChat(stats);
            
            log.info("[timestamp:{}] [stage:Service] [task:statistics] [action:record] - kb:{} question:{}",
                System.currentTimeMillis(), session.getKnowledgeBaseId(), 
                question.substring(0, Math.min(30, question.length())));
        } catch (Exception e) {
            log.warn("[timestamp:{}] [stage:Service] [task:statistics] [action:failed] - error:{}",
                System.currentTimeMillis(), e.getMessage());
        }
    }

    /**
     * Build context from search results
     */
    private String buildContext(List<Map<String, Object>> searchResults) {
        if (searchResults.isEmpty()) {
            return "No relevant document content found. Please upload more related documents or try another question.";
        }

        StringBuilder context = new StringBuilder();
        int totalLength = 0;

        for (int i = 0; i < searchResults.size(); i++) {
            Map<String, Object> result = searchResults.get(i);
            String content = (String) result.get("content");

            if (totalLength + content.length() > maxContextLength) {
                content = content.substring(0, maxContextLength - totalLength);
            }

            context.append("【Source ").append(i + 1).append("】\n");
            context.append(content).append("\n\n");
            totalLength += content.length() + 20;

            if (totalLength >= maxContextLength) break;
        }

        return context.toString();
    }

    /**
     * 多知识库联合问答（流式）
     */
    public void streamMultiKbQuery(List<UUID> kbIds, String question, StreamCallback callback) {
        String messageId = UUID.randomUUID().toString();
        log.info("[SSE] streamMultiKbQuery start - kbs:{} message:{}", kbIds, messageId);
        try {
            callback.onStart(messageId, null);
            List<Map<String, Object>> allResults = new ArrayList<>();
            for (UUID kbId : kbIds) {
                List<Map<String, Object>> results = embeddingService.search(kbId, question, topK);
                for (Map<String, Object> result : results) result.put("knowledgeBaseId", kbId);
                allResults.addAll(results);
            }
            allResults.sort((a, b) -> Double.compare(
                    ((Number) b.getOrDefault("score", 0.0)).doubleValue(),
                    ((Number) a.getOrDefault("score", 0.0)).doubleValue()));
            List<Map<String, Object>> topResults = allResults.stream().limit(topK).toList();
            emitSources(callback, topResults);

            String prompt = buildMultiKbPrompt(question, buildContext(topResults), kbIds.size());
            StringBuilder answer = new StringBuilder();
            streamGenerateAnswer(prompt, chunk -> {
                answer.append(chunk);
                callback.onChunk(chunk);
            });
            callback.onDone(messageId, 0, 0);
        } catch (Exception e) {
            log.error("[SSE] streamMultiKbQuery error: {}", e.getMessage(), e);
            callback.onError("STREAM_ERROR", e.getMessage() == null ? "生成失败" : e.getMessage());
        }
    }

    /**
     * Build prompt for LLM
     */
    private String buildPrompt(String question, String context) {
        return String.format(
            "You are a professional knowledge base assistant. Answer based on the provided documents.\n\n" +
            "## Requirements:\n" +
            "1. Only answer based on the documents provided\n" +
            "2. If no relevant info, clearly tell the user\n" +
            "3. Be accurate and complete\n" +
            "4. Use Chinese unless user uses English\n\n" +
            "## Document Content:\n%s\n\n" +
            "## User Question:\n%s\n\n" +
            "## Answer:\n",
            context, question
        );
    }

    /**
     * 构建多知识库 Prompt
     */
    private String buildMultiKbPrompt(String question, String context, int kbCount) {
        return String.format(
            "You are a professional knowledge base assistant. Answer based on documents from %d knowledge bases.\n\n" +
            "## Requirements:\n" +
            "1. Only answer based on the documents provided\n" +
            "2. If no relevant info, clearly tell the user\n" +
            "3. Be accurate and complete\n" +
            "4. Use Chinese unless user uses English\n" +
            "5. When citing sources, indicate which knowledge base they come from\n\n" +
            "## Document Content:\n%s\n\n" +
            "## User Question:\n%s\n\n" +
            "## Answer:\n",
            kbCount, context, question
        );
    }

    /**
     * Call LLM to generate answer
     */
    private String generateAnswer(String prompt) {
        // If no API key, return mock answer
        if (llmApiKey().isEmpty()) {
            return generateMockAnswer(prompt);
        }

        try {
            Map<String, Object> requestBody = buildLLMRequest(prompt);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(llmApiKey());

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                llmApiUrl(), request, String.class);

            return parseLLMResponse(response.getBody());

        } catch (Exception e) {
            log.warn("[timestamp:{}] [stage:Service] [task:generate-answer] [action:fallback] - error:{}, using mock",
                System.currentTimeMillis(), e.getMessage());
            return generateMockAnswer(prompt);
        }
    }

    /**
     * Build LLM request body
     */
    private Map<String, Object> buildLLMRequest(String prompt) {
        Map<String, Object> requestBody = new HashMap<>();

        List<Map<String, String>> messages = new ArrayList<>();

        Map<String, String> systemMsg = new HashMap<>();
        systemMsg.put("role", "system");
        systemMsg.put("content", "You are a professional knowledge base assistant.");
        messages.add(systemMsg);

        Map<String, String> userMsg = new HashMap<>();
        userMsg.put("role", "user");
        userMsg.put("content", prompt);
        messages.add(userMsg);

        requestBody.put("messages", messages);
        requestBody.put("model", llmModel());
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);

        if ("deepseek".equals(llmProvider())) {
            requestBody.put("stream", false);
        }

        return requestBody;
    }

    /**
     * Parse LLM response
     */
    private String parseLLMResponse(String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode choices = root.get("choices");

            if (choices != null && choices.isArray() && choices.size() > 0) {
                JsonNode message = choices.get(0).get("message");
                if (message != null) {
                    String content = message.get("content").asText();
                    return cleanMarkdown(content);
                }
            }

            JsonNode contentNode = root.get("content");
            if (contentNode != null) {
                return cleanMarkdown(contentNode.asText());
            }

            return "Answer generation failed, please try again.";

        } catch (Exception e) {
            log.error("[timestamp:{}] [stage:Service] [task:parse-response] [action:error] - error:{}",
                System.currentTimeMillis(), e.getMessage());
            return "Answer generation failed, please try again.";
        }
    }

    /**
     * Clean markdown formatting
     */
    private String cleanMarkdown(String content) {
        if (content == null) return "";
        content = content.replaceAll("^```\\w*\\n?", "");
        content = content.replaceAll("```$", "");
        return content.trim();
    }

    /**
     * Generate mock answer (for testing or no API key)
     */
    private String generateMockAnswer(String prompt) {
        String question = "";
        String[] lines = prompt.split("\\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            if (lines[i].contains("User Question:") || lines[i].contains("Question:")) {
                question = lines[i].replaceAll(".*(User Question:|Question:)", "").trim();
                break;
            }
        }

        return "## Mock Answer\n\n" +
            "Question: " + question + "\n\n" +
            "### System Notice\n" +
            "No LLM API key configured, returning mock answer.\n\n" +
            "### Configuration Steps:\n" +
            "1. Open Settings page `/settings`\n" +
            "2. Configure the following:\n" +
            "   - `LLM_API_KEY`: Your DeepSeek/OpenAI API key\n" +
            "   - `LLM_MODEL`: Model to use (default: deepseek-chat)\n\n" +
            "### Feature Description\n" +
            "After configuration, system will:\n" +
            "1. Vectorize your documents and store in memory\n" +
            "2. Search for most relevant document chunks\n" +
            "3. Call LLM to generate answer based on documents\n" +
            "4. Include reference sources in answer\n\n" +
            "*To test full functionality, configure API key and try again.*";
    }

    /**
     * Build sources JSON
     */
    private String buildSourcesJson(List<Map<String, Object>> searchResults) {
        List<Map<String, Object>> sources = new ArrayList<>();

        for (Map<String, Object> result : searchResults) {
            Map<String, Object> source = new HashMap<>();
            source.put("id", result.get("id"));
            source.put("content", truncateContent((String) result.get("content"), 200));
            source.put("score", result.get("score"));
            sources.add(source);
        }

        try {
            return objectMapper.writeValueAsString(sources);
        } catch (Exception e) {
            return "[]";
        }
    }

    /**
     * Truncate content
     */
    private String truncateContent(String content, int maxLength) {
        if (content == null) return "";
        return content.length() > maxLength ? content.substring(0, maxLength) + "..." : content;
    }

    /**
     * Create session
     *
     * @param knowledgeBaseId 知识库ID
     * @param title          会话标题（可为空）
     * @param userId         创建者ID（用于校验权限，由 Controller 从 SecurityContext 获取）
     */
    @Transactional
    public ChatSession createSession(UUID knowledgeBaseId, String title, UUID userId) {
        ChatSession session = new ChatSession();
        session.setKnowledgeBaseId(knowledgeBaseId);
        session.setTitle(title != null ? title : "New Conversation");
        session.setMessageCount(0);
        session.setUserId(userId);  // 修复：设置 userId

        log.info("[RAG Service] 创建会话，KB:{}，userId:{}，title:{}",
                knowledgeBaseId, userId, title);

        return sessionRepository.save(session);
    }

    /**
     * Get session by ID
     */
    public ChatSession getSessionById(UUID sessionId) {
        return sessionRepository.findById(sessionId).orElse(null);
    }

    /**
     * Get session history
     */
    public List<ChatMessage> getSessionHistory(UUID sessionId) {
        return messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    /**
     * Get all sessions for knowledge base
     */
    public List<ChatSession> getSessions(UUID knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            return new ArrayList<>();
        }
        return sessionRepository.findByKnowledgeBaseIdOrderByUpdatedAtDesc(knowledgeBaseId);
    }

    /**
     * Delete session
     */
    @Transactional
    public void deleteSession(UUID sessionId) {
        List<ChatMessage> messages = messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
        messageRepository.deleteAll(messages);
        sessionRepository.deleteById(sessionId);

        log.info("[timestamp:{}] [stage:Service] [task:delete-session] [action:delete] - session ID:{}",
            System.currentTimeMillis(), sessionId);
    }
}