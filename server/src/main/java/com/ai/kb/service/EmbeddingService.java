package com.ai.kb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * Embedding 生成与 pgvector 持久化检索。
 * 无 API key 时用确定性 Mock 向量，便于离线验证完整链路。
 */
@Slf4j
@Service
public class EmbeddingService {

    private final ModelConfigService modelConfigService;
    private final JdbcTemplate jdbcTemplate;

    private String embeddingApiUrl() { return modelConfigService.current().getEmbeddingApiUrl(); }
    private String embeddingApiKey() { return modelConfigService.embeddingKey(); }
    private String embeddingModel() { return modelConfigService.current().getEmbeddingModel(); }
    private int embeddingDimension() { return modelConfigService.current().getEmbeddingDimension(); }

    @Value("${rag.top-k:5}")
    private int topK;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    /** 表向量维度缓存；记录读取时的期望维度，配置切换后自动失效重查。 */
    private volatile Integer tableDimension;
    private volatile Integer cachedExpectedDimension;

    public EmbeddingService(ModelConfigService modelConfigService, JdbcTemplate jdbcTemplate) {
        this.modelConfigService = modelConfigService;
        this.jdbcTemplate = jdbcTemplate;
        this.restTemplate = new RestTemplate();
        this.objectMapper = new ObjectMapper();
    }

    public int getVectorDimension() {
        return embeddingDimension();
    }

    /** 向量 ID 必须与 DocumentChunk.id 一致，删除时才能按 chunk 定位清理。 */
    public String generateAndStoreEmbedding(UUID knowledgeBaseId, UUID chunkId, String content) {
        List<Float> embedding = generateEmbedding(content);
        int dimension = embedding.size();
        if (dimension != embeddingDimension()) {
            throw new IllegalStateException("向量维度不匹配：模型输出 " + dimension
                    + " 维，配置期望 " + embeddingDimension() + " 维");
        }
        int dbDimension = resolveTableDimension();
        if (dbDimension > 0 && dbDimension != dimension) {
            throw new IllegalStateException("表向量维度为 " + dbDimension + " 维，当前模型输出 "
                    + dimension + " 维；请执行 ALTER TABLE document_embedding "
                    + "ALTER COLUMN embedding TYPE vector(" + dimension + ") 并重建索引");
        }

        UUID documentId = findDocumentId(chunkId);
        if (documentId == null) {
            throw new IllegalStateException("切片不存在，无法写入向量: " + chunkId);
        }

        jdbcTemplate.update(
                "INSERT INTO document_embedding (chunk_id, knowledge_base_id, document_id, model, dimension, embedding) "
                        + "VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, CAST(? AS vector)) "
                        + "ON CONFLICT (chunk_id) DO UPDATE SET "
                        + "knowledge_base_id = EXCLUDED.knowledge_base_id, "
                        + "document_id = EXCLUDED.document_id, model = EXCLUDED.model, "
                        + "dimension = EXCLUDED.dimension, embedding = EXCLUDED.embedding",
                chunkId.toString(), knowledgeBaseId.toString(), documentId.toString(),
                embeddingModel(), dimension, toPgVector(embedding));

        log.debug("[timestamp:{}] [stage:Service] [task:store-embedding] [action:success] - KB:{} chunk:{} dim:{}",
                System.currentTimeMillis(), knowledgeBaseId, chunkId, dimension);
        return chunkId.toString();
    }

    private UUID findDocumentId(UUID chunkId) {
        try {
            String id = jdbcTemplate.queryForObject(
                    "SELECT document_id::text FROM document_chunk WHERE id = ?::uuid", String.class,
                    chunkId.toString());
            return id == null ? null : UUID.fromString(id);
        } catch (DataAccessException e) {
            log.warn("[Embedding] 查询切片所属文档失败: {}", e.getMessage());
            return null;
        }
    }

    /** pgvector 元数据里的 atttypmod 即声明维度；-1 表示未限定维度。 */
    private int resolveTableDimension() {
        int expected = embeddingDimension();
        Integer cached = tableDimension;
        Integer cachedExpected = cachedExpectedDimension;
        if (cached != null && cachedExpected != null && cachedExpected == expected) return cached;
        try {
            Integer dim = jdbcTemplate.queryForObject(
                    "SELECT atttypmod FROM pg_attribute "
                            + "WHERE attrelid = 'document_embedding'::regclass AND attname = 'embedding'",
                    Integer.class);
            int resolved = dim == null ? -1 : dim;
            tableDimension = resolved;
            cachedExpectedDimension = expected;
            return resolved;
        } catch (DataAccessException e) {
            log.warn("[Embedding] 无法读取向量表维度（表可能尚未初始化）: {}", e.getMessage());
            return -1;
        }
    }

    /** 供管理端在切换维度后刷新缓存。 */
    public void refreshTableDimension() {
        tableDimension = null;
        cachedExpectedDimension = null;
    }

    private String toPgVector(List<Float> vector) {
        StringBuilder sb = new StringBuilder(vector.size() * 8 + 2);
        sb.append('[');
        for (int i = 0; i < vector.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.ROOT, "%.6f", vector.get(i)));
        }
        return sb.append(']').toString();
    }

    private List<Float> generateEmbedding(String text) {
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
            if (data != null && data.isArray() && !data.isEmpty()) {
                JsonNode embeddingNode = data.get(0).get("embedding");
                List<Float> result = new ArrayList<>();
                for (JsonNode value : embeddingNode) result.add(value.floatValue());
                return result;
            }
            throw new RuntimeException("Embedding API response format error");
        } catch (Exception e) {
            log.warn("[timestamp:{}] [stage:Service] [task:generate-embedding] [action:fallback] - error:{}, using mock",
                    System.currentTimeMillis(), e.getMessage());
            return generateMockEmbedding(text);
        }
    }

    /** Mock 向量 L2 归一化后与真实向量同构，可离线验证 pgvector 链路。 */
    private List<Float> generateMockEmbedding(String text) {
        int dimension = getVectorDimension();
        List<Float> vector = new ArrayList<>();
        Random random = new Random(text.hashCode());
        float norm = 0;
        for (int i = 0; i < dimension; i++) {
            float value = random.nextFloat() * 2 - 1;
            vector.add(value);
            norm += value * value;
        }
        norm = (float) Math.sqrt(norm);
        for (int i = 0; i < vector.size(); i++) vector.set(i, vector.get(i) / norm);
        return vector;
    }

    /** pgvector 余弦距离检索；DB 异常降级为空列表，不影响问答可用性。 */
    public List<Map<String, Object>> search(UUID knowledgeBaseId, String query, int topK) {
        List<Float> queryVector = generateEmbedding(query);
        String vectorLiteral = toPgVector(queryVector);
        String sql =
                "SELECT e.chunk_id::text AS id, c.content, e.document_id::text AS document_id, "
                        + "d.file_name AS file_name, 1 - (e.embedding <=> CAST(? AS vector)) AS score "
                        + "FROM document_embedding e "
                        + "JOIN document_chunk c ON c.id = e.chunk_id "
                        + "JOIN document d ON d.id = e.document_id "
                        + "WHERE e.knowledge_base_id = ?::uuid "
                        + "ORDER BY e.embedding <=> CAST(? AS vector) LIMIT ?";
        try {
            List<Map<String, Object>> results = jdbcTemplate.query(sql, (rs, rowNum) -> {
                Map<String, Object> row = new HashMap<>();
                row.put("id", rs.getString("id"));
                row.put("chunkId", rs.getString("id"));
                row.put("documentId", rs.getString("document_id"));
                row.put("fileName", rs.getString("file_name"));
                row.put("content", rs.getString("content"));
                row.put("score", rs.getDouble("score"));
                return row;
            }, vectorLiteral, knowledgeBaseId.toString(), vectorLiteral, topK);

            log.debug("[timestamp:{}] [stage:Service] [task:vector-search] [action:success] - KB:{} topK:{} results:{}",
                    System.currentTimeMillis(), knowledgeBaseId, topK, results.size());
            return results;
        } catch (DataAccessException e) {
            log.warn("[timestamp:{}] [stage:Service] [task:vector-search] [action:fallback] - KB:{} error:{}",
                    System.currentTimeMillis(), knowledgeBaseId, e.getMessage());
            return new ArrayList<>();
        }
    }

    public void deleteEmbedding(UUID knowledgeBaseId, String vectorId) {
        try {
            jdbcTemplate.update(
                    "DELETE FROM document_embedding WHERE knowledge_base_id = ?::uuid AND chunk_id = ?::uuid",
                    knowledgeBaseId.toString(), vectorId);
        } catch (DataAccessException e) {
            log.warn("[Embedding] 删除向量失败: {}", e.getMessage());
        }
    }

    public void clearKnowledgeBase(UUID knowledgeBaseId) {
        jdbcTemplate.update(
                "DELETE FROM document_embedding WHERE knowledge_base_id = ?::uuid",
                knowledgeBaseId.toString());
        tableDimension = null;
        log.info("已清空知识库向量: {}", knowledgeBaseId);
    }

    /** 统计已落库向量数，供运维核对。 */
    public long countByKnowledgeBase(UUID knowledgeBaseId) {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM document_embedding WHERE knowledge_base_id = ?::uuid",
                    Long.class, knowledgeBaseId.toString());
            return count == null ? 0L : count;
        } catch (DataAccessException e) {
            log.warn("[Embedding] 统计向量失败: {}", e.getMessage());
            return 0L;
        }
    }
}
