package com.ai.kb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * Embedding Service - Vector Embedding Generation and Storage
 * 
 * Note: This is a simplified version using Mock vectors.
 * For production, configure Milvus and embedding API keys.
 * 
 * Features:
 * - Generate embedding vectors (Mock for local testing)
 * - Vector search (simplified in-memory for local testing)
 * - Support for OpenAI/DeepSeek embedding API
 */
@Slf4j
@Service
public class EmbeddingService {
    
    private final ModelConfigService modelConfigService;

    private String embeddingApiUrl() { return modelConfigService.current().getEmbeddingApiUrl(); }
    private String embeddingApiKey() { return modelConfigService.embeddingKey(); }
    private String embeddingModel() { return modelConfigService.current().getEmbeddingModel(); }
    private int embeddingDimension() { return modelConfigService.current().getEmbeddingDimension(); }
    
    @Value("${rag.top-k:5}")
    private int topK;
    
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    
    // In-memory vector store for local testing (knowledgeBaseId -> List of chunks)
    private final Map<UUID, List<Map<String, Object>>> vectorStore = new HashMap<>();
    
    // Vector dimension mapping
    private static final Map<String, Integer> DIMENSION_MAP = Map.of(
        "text-embedding-ada-002", 1536,
        "text-embedding-3-small", 1536,
        "text-embedding-3-large", 3072,
        "deepseek-embed", 1536
    );
    
    public EmbeddingService(ModelConfigService modelConfigService) {
        this.modelConfigService = modelConfigService;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }
    
    /**
     * Get vector dimension
     */
    public int getVectorDimension() {
        return embeddingDimension();
    }
    
    /**
     * Generate and store embedding
     */
    public String generateAndStoreEmbedding(UUID knowledgeBaseId, UUID chunkId, String content) {
        // Generate vector
        List<Float> embedding = generateEmbedding(content);
        
        // Store in memory (for local testing)
        List<Map<String, Object>> kbChunks = vectorStore.computeIfAbsent(knowledgeBaseId, k -> new ArrayList<>());
        
        Map<String, Object> chunkData = new HashMap<>();
        chunkData.put("id", chunkId.toString());
        chunkData.put("content", content);
        chunkData.put("embedding", embedding);
        kbChunks.add(chunkData);
        
        log.debug("[timestamp:{}] [stage:Service] [task:store-embedding] [action:success] - KB:{} chunk:{} content length:{}", 
            System.currentTimeMillis(), knowledgeBaseId, chunkId, content.length());
        
        return chunkId.toString();
    }
    
    /**
     * Generate embedding vector
     */
    private List<Float> generateEmbedding(String text) {
        // If no API key, use mock vectors
        if (embeddingApiKey().isEmpty()) {
            return generateMockEmbedding(text);
        }
        
        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", embeddingModel());
            requestBody.put("input", text);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(embeddingApiKey());
            
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(requestBody, headers);
            
            ResponseEntity<String> response = restTemplate.postForEntity(
                embeddingApiUrl(), request, String.class);
            
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode data = root.get("data");
            
            if (data != null && data.isArray() && data.size() > 0) {
                JsonNode embeddingNode = data.get(0).get("embedding");
                List<Float> result = new ArrayList<>();
                for (JsonNode value : embeddingNode) {
                    result.add(value.floatValue());
                }
                return result;
            }
            
            throw new RuntimeException("Embedding API response format error");
            
        } catch (Exception e) {
            log.warn("[timestamp:{}] [stage:Service] [task:generate-embedding] [action:fallback] - error:{}, using mock", 
                System.currentTimeMillis(), e.getMessage());
            return generateMockEmbedding(text);
        }
    }
    
    /**
     * Generate mock embedding (deterministic based on text hash)
     */
    private List<Float> generateMockEmbedding(String text) {
        int dimension = getVectorDimension();
        List<Float> vector = new ArrayList<>();
        
        // Use text hash as seed for deterministic vectors
        Random random = new Random(text.hashCode());
        float norm = 0;
        
        for (int i = 0; i < dimension; i++) {
            float value = random.nextFloat() * 2 - 1;
            vector.add(value);
            norm += value * value;
        }
        
        // L2 normalization
        norm = (float) Math.sqrt(norm);
        for (int i = 0; i < vector.size(); i++) {
            vector.set(i, vector.get(i) / norm);
        }
        
        return vector;
    }
    
    /**
     * Vector similarity search (in-memory cosine similarity)
     */
    public List<Map<String, Object>> search(UUID knowledgeBaseId, String query, int topK) {
        // Generate query vector
        List<Float> queryVector = generateEmbedding(query);
        
        // Get stored chunks
        List<Map<String, Object>> kbChunks = vectorStore.get(knowledgeBaseId);
        if (kbChunks == null || kbChunks.isEmpty()) {
            log.debug("[timestamp:{}] [stage:Service] [task:vector-search] [action:skip] - no chunks for KB:{}", 
                System.currentTimeMillis(), knowledgeBaseId);
            return new ArrayList<>();
        }
        
        // Calculate cosine similarity
        List<Map<String, Object>> results = new ArrayList<>();
        
        for (Map<String, Object> chunk : kbChunks) {
            @SuppressWarnings("unchecked")
            List<Float> chunkVector = (List<Float>) chunk.get("embedding");
            
            float similarity = cosineSimilarity(queryVector, chunkVector);
            
            Map<String, Object> result = new HashMap<>();
            result.put("id", chunk.get("id"));
            result.put("content", chunk.get("content"));
            result.put("score", (double) similarity);
            results.add(result);
        }
        
        // Sort by similarity and take top K
        results.sort((a, b) -> Float.compare(
            ((Number) b.get("score")).floatValue(),
            ((Number) a.get("score")).floatValue()
        ));
        
        int limit = Math.min(topK, results.size());
        List<Map<String, Object>> topResults = results.subList(0, limit);
        
        log.debug("[timestamp:{}] [stage:Service] [task:vector-search] [action:success] - KB:{} topK:{} results:{}", 
            System.currentTimeMillis(), knowledgeBaseId, topK, topResults.size());
        
        return topResults;
    }
    
    /**
     * Calculate cosine similarity
     */
    private float cosineSimilarity(List<Float> vec1, List<Float> vec2) {
        if (vec1 == null || vec2 == null || vec1.size() != vec2.size()) {
            return 0;
        }
        
        float dotProduct = 0;
        float norm1 = 0;
        float norm2 = 0;
        
        for (int i = 0; i < vec1.size(); i++) {
            dotProduct += vec1.get(i) * vec2.get(i);
            norm1 += vec1.get(i) * vec1.get(i);
            norm2 += vec2.get(i) * vec2.get(i);
        }
        
        if (norm1 == 0 || norm2 == 0) {
            return 0;
        }
        
        return dotProduct / ((float) Math.sqrt(norm1) * (float) Math.sqrt(norm2));
    }
    
    /**
     * Delete embedding
     */
    public void deleteEmbedding(UUID knowledgeBaseId, String vectorId) {
        List<Map<String, Object>> kbChunks = vectorStore.get(knowledgeBaseId);
        if (kbChunks == null) return;
        
        kbChunks.removeIf(chunk -> chunk.get("id").equals(vectorId));
        
        log.debug("[timestamp:{}] [stage:Service] [task:delete-embedding] [action:success] - KB:{} vector ID:{}", 
            System.currentTimeMillis(), knowledgeBaseId, vectorId);
    }
    
    /**
     * Clear all vectors for a knowledge base (for testing)
     */
    public void clearKnowledgeBase(UUID knowledgeBaseId) {
        vectorStore.remove(knowledgeBaseId);
        log.info("[timestamp:{}] [stage:Service] [task:clear-kb] [action:success] - KB:{}", 
            System.currentTimeMillis(), knowledgeBaseId);
    }
}