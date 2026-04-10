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
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${llm.api.url:https://api.deepseek.com/v1/chat/completions}")
    private String llmApiUrl;

    @Value("${llm.api.key:}")
    private String llmApiKey;

    @Value("${llm.model:deepseek-chat}")
    private String llmModel;

    @Value("${llm.temperature:0.7}")
    private double temperature;

    @Value("${llm.max_tokens:2000}")
    private int maxTokens;

    @Value("${llm.provider:deepseek}")
    private String llmProvider;

    @Value("${rag.top-k:5}")
    private int topK;

    @Value("${rag.max-context-length:4000}")
    private int maxContextLength;

    public RAGService(ChatSessionRepository sessionRepository,
                      ChatMessageRepository messageRepository,
                      EmbeddingService embeddingService,
                      StatisticsService statisticsService) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.embeddingService = embeddingService;
        this.statisticsService = statisticsService;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    // ═══════════════════════════════════════════════════════════════════
    // Stream Callback Interface
    // ═══════════════════════════════════════════════════════════════════
    
    /**
     * 流式回调接口
     */
    public interface StreamCallback {
        void onChunk(String chunk);
        void onSources(List<Map<String, Object>> sources);
        void onComplete(String fullAnswer);
        void onError(String error);
    }

    /**
     * 流式知识问答
     */
    public void streamQuery(UUID sessionId, String question, StreamCallback callback) {
        ChatSession session = sessionRepository.findById(sessionId)
            .orElseThrow(() -> new RuntimeException("Session not found: " + sessionId));

        log.info("[SSE] streamQuery start - session:{} question:{}", 
            sessionId, question.substring(0, Math.min(50, question.length())));

        try {
            // 1. 向量检索
            List<Map<String, Object>> searchResults = embeddingService.search(
                session.getKnowledgeBaseId(), question, topK);

            // 2. 返回来源
            callback.onSources(searchResults);

            // 3. 构建上下文
            String context = buildContext(searchResults);

            // 4. 构建 Prompt
            String prompt = buildPrompt(question, context);

            // 5. 流式调用 LLM（逐字返回）
            String fullAnswer = streamGenerateAnswer(prompt, callback);

            // 6. 完成
            callback.onComplete(fullAnswer);

        } catch (Exception e) {
            log.error("[SSE] streamQuery error: {}", e.getMessage());
            callback.onError(e.getMessage());
        }
    }

    /**
     * 流式生成答案（逐字返回）
     */
    private String streamGenerateAnswer(String prompt, StreamCallback callback) {
        // 如果没有配置 API Key，返回模拟流式输出
        if (llmApiKey == null || llmApiKey.isEmpty()) {
            String demoAnswer = "您好！我是 AI 知识库助手。\n\n" +
                "我已收到您的问题，正在从知识库中检索相关内容...\n\n" +
                "【提示】请在设置页面配置 LLM API Key 以启用真正的 AI 问答功能。\n" +
                "支持的 provider：deepseek、openai、anthropic 等。";
            
            // 模拟流式输出
            StringBuilder fullAnswer = new StringBuilder();
            for (int i = 0; i < demoAnswer.length(); i++) {
                String chunk = String.valueOf(demoAnswer.charAt(i));
                fullAnswer.append(chunk);
                callback.onChunk(chunk);
                try {
                    Thread.sleep(30); // 模拟打字效果
                } catch (InterruptedException e) {
                    break;
                }
            }
            return fullAnswer.toString();
        }

        // 实际调用 LLM API
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(llmApiKey);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", llmModel);
            requestBody.put("messages", List.of(
                Map.of("role", "system", "content", "You are a helpful AI assistant."),
                Map.of("role", "user", "content", prompt)
            ));
            requestBody.put("temperature", temperature);
            requestBody.put("max_tokens", maxTokens);
            // 启用流式
            requestBody.put("stream", true);

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            // 使用 RestTemplate 的 exchange 方法（不支持流式，需要用 WebClient）
            // 这里简化处理：调用非流式 API 然后模拟流式输出
            // 生产环境建议使用 WebClient

            // 暂时使用同步调用 + 模拟流式
            String answer = generateAnswer(prompt);
            StringBuilder fullAnswer = new StringBuilder();
            for (int i = 0; i < answer.length(); i++) {
                String chunk = String.valueOf(answer.charAt(i));
                fullAnswer.append(chunk);
                callback.onChunk(chunk);
            }
            return fullAnswer.toString();

        } catch (Exception e) {
            log.error("[SSE] LLM 调用失败: {}", e.getMessage());
            callback.onChunk("[LLM 调用失败: " + e.getMessage() + "]");
            return "[LLM 调用失败: " + e.getMessage() + "]";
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
        log.info("[SSE] streamMultiKbQuery start - kbs:{} question:{}",
            kbIds, question.substring(0, Math.min(50, question.length())));

        try {
            // 1. 从多个知识库检索
            List<Map<String, Object>> allResults = new ArrayList<>();
            for (UUID kbId : kbIds) {
                List<Map<String, Object>> results = embeddingService.search(kbId, question, topK);
                // 添加知识库标识
                for (Map<String, Object> result : results) {
                    result.put("knowledgeBaseId", kbId);
                }
                allResults.addAll(results);
            }

            // 2. 按相似度排序并取 topK
            allResults.sort((a, b) -> {
                Double scoreA = (Double) a.getOrDefault("score", 0.0);
                Double scoreB = (Double) b.getOrDefault("score", 0.0);
                return scoreB.compareTo(scoreA);
            });
            List<Map<String, Object>> topResults = allResults.stream()
                .limit(topK)
                .toList();

            // 3. 返回来源
            callback.onSources(topResults);

            // 4. 构建上下文
            String context = buildContext(topResults);

            // 5. 构建 Prompt（添加多知识库标识）
            String prompt = buildMultiKbPrompt(question, context, kbIds.size());

            // 6. 流式调用 LLM
            String fullAnswer = streamGenerateAnswer(prompt, callback);

            // 7. 完成
            callback.onComplete(fullAnswer);

        } catch (Exception e) {
            log.error("[SSE] streamMultiKbQuery error: {}", e.getMessage());
            callback.onError(e.getMessage());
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
        if (llmApiKey == null || llmApiKey.isEmpty()) {
            return generateMockAnswer(prompt);
        }

        try {
            Map<String, Object> requestBody = buildLLMRequest(prompt);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(llmApiKey);

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                llmApiUrl, request, String.class);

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
        requestBody.put("model", llmModel);
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);

        if ("deepseek".equals(llmProvider)) {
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