package com.ai.kb.service;

import com.ai.kb.entity.ModelConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmbeddingPgVectorTest {

    private ModelConfigService configService;
    private JdbcTemplate jdbcTemplate;
    private EmbeddingService service;
    private UUID kbId;

    @BeforeEach
    void setUp() {
        configService = Mockito.mock(ModelConfigService.class);
        jdbcTemplate = Mockito.mock(JdbcTemplate.class);
        service = new EmbeddingService(configService, jdbcTemplate);
        kbId = UUID.randomUUID();

        ModelConfig cfg = new ModelConfig();
        cfg.setEmbeddingModel("text-embedding-3-small");
        cfg.setEmbeddingApiUrl("https://api.openai.com/v1/embeddings");
        cfg.setEmbeddingDimension(1536);
        when(configService.current()).thenReturn(cfg);
        when(configService.embeddingKey()).thenReturn("");
    }

    @Test
    void searchUsesCosineDistanceAndReturnsDocumentFields() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    RowMapper<Map<String, Object>> mapper = invocation.getArgument(1);
                    var rs = Mockito.mock(java.sql.ResultSet.class);
                    when(rs.getString("id")).thenReturn("chunk-1");
                    when(rs.getString("document_id")).thenReturn("doc-1");
                    when(rs.getString("file_name")).thenReturn("手册.pdf");
                    when(rs.getString("content")).thenReturn("正文段落");
                    when(rs.getDouble("score")).thenReturn(0.87);
                    return List.of(mapper.mapRow(rs, 0));
                });

        List<Map<String, Object>> results = service.search(kbId, "如何重置密码", 5);

        assertEquals(1, results.size());
        assertEquals("chunk-1", results.get(0).get("id"));
        assertEquals("doc-1", results.get(0).get("documentId"));
        assertEquals("手册.pdf", results.get(0).get("fileName"));
        assertEquals("正文段落", results.get(0).get("content"));
        assertEquals(0.87, (Double) results.get(0).get("score"), 0.0001);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(), any(), any(), any());
        String sql = sqlCaptor.getValue();
        assertTrue(sql.contains("<=>"), "应使用 pgvector 余弦距离操作符");
        assertTrue(sql.contains("1 - (e.embedding <=>"), "相似度口径应为 1 - 距离");
        assertTrue(sql.contains("ORDER BY e.embedding <=>"), "应按距离排序");
        assertTrue(sql.contains("LIMIT ?"), "应使用参数化 LIMIT");
    }

    @Test
    void searchFallsBackToEmptyOnDbError() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(), any(), any(), any()))
                .thenThrow(new org.springframework.dao.DataRetrievalFailureException("relation missing"));

        List<Map<String, Object>> results = service.search(kbId, "query", 5);
        assertTrue(results.isEmpty());
    }

    @Test
    void storeRejectsDimensionMismatchWithConfig() {
        ModelConfig cfg = configService.current();
        cfg.setEmbeddingDimension(1024);
        when(configService.embeddingKey()).thenReturn("sk-test");
        var restTemplate = Mockito.mock(org.springframework.web.client.RestTemplate.class);
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok(
                        "{\"data\":[{\"embedding\":[" + "0.1,".repeat(1023) + "0.1]}]}"));
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);

        // 1024 维与表 1536 维不一致：应在写入前拒绝，且不能执行 INSERT
        when(jdbcTemplate.queryForObject(startsWith("SELECT atttypmod"), eq(Integer.class)))
                .thenReturn(1536);

        UUID chunkId = UUID.randomUUID();
        assertThrows(IllegalStateException.class,
                () -> service.generateAndStoreEmbedding(kbId, chunkId, "内容"));
        verify(jdbcTemplate, never()).update(startsWith("INSERT INTO document_embedding"), any(), any(), any(), any(), any());
    }

    @Test
    void storeWritesVectorWithPgCast() {
        when(jdbcTemplate.queryForObject(startsWith("SELECT document_id"), eq(String.class), any()))
                .thenReturn(UUID.randomUUID().toString());
        when(jdbcTemplate.queryForObject(startsWith("SELECT atttypmod"), eq(Integer.class)))
                .thenReturn(1536);
        when(configService.embeddingKey()).thenReturn("sk-test");
        var restTemplate = Mockito.mock(org.springframework.web.client.RestTemplate.class);
        when(restTemplate.postForEntity(anyString(), any(), eq(String.class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok(
                        "{\"data\":[{\"embedding\":[" + "0.1,".repeat(1535) + "0.1]}]}"));
        ReflectionTestUtils.setField(service, "restTemplate", restTemplate);

        UUID chunkId = UUID.randomUUID();
        String vectorId = service.generateAndStoreEmbedding(kbId, chunkId, "内容");

        assertEquals(chunkId.toString(), vectorId);
        org.mockito.ArgumentCaptor<Object[]> argsCaptor = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(contains("INSERT INTO document_embedding"), argsCaptor.capture());
        Object[] args = argsCaptor.getValue();
        assertEquals("text-embedding-3-small", args[3]);
        assertEquals(1536, args[4]);
        String literal = (String) args[5];
        assertTrue(literal.startsWith("[") && literal.endsWith("]"));
        assertEquals(1536, literal.split(",").length);
    }

    @Test
    void deleteAndClearUseKbScope() {
        String vectorId = UUID.randomUUID().toString();
        service.deleteEmbedding(kbId, vectorId);
        verify(jdbcTemplate).update(
                contains("DELETE FROM document_embedding WHERE knowledge_base_id"),
                eq(kbId.toString()), eq(vectorId));

        service.clearKnowledgeBase(kbId);
        verify(jdbcTemplate).update(
                eq("DELETE FROM document_embedding WHERE knowledge_base_id = ?::uuid"),
                eq(kbId.toString()));
    }
}
