package com.ai.kb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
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
                      EmbeddingService embeddingService) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.embeddingService = embeddingService;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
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
        
        log.info("[timestamp:{}] [stage:Service] [task:knowledge-qa] [action:complete] - session:{} answer length:{} source count:{}", 
            System.currentTimeMillis(), sessionId, answer.length(), searchResults.size());
        
        return assistantMessage;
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
     */
    @Transactional
    public ChatSession createSession(UUID knowledgeBaseId, String title) {
        ChatSession session = new ChatSession();
        session.setKnowledgeBaseId(knowledgeBaseId);
        session.setTitle(title != null ? title : "New Conversation");
        session.setMessageCount(0);
        
        log.info("[timestamp:{}] [stage:Service] [task:create-session] [action:create] - KB:{} title:{}", 
            System.currentTimeMillis(), knowledgeBaseId, title);
        
        return sessionRepository.save(session);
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