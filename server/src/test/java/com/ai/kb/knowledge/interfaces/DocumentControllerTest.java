package com.ai.kb.knowledge.interfaces;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-doc-controller-test-secret-32-bytes",
        "agent.checkpoint.provider=memory",
        "embedding.provider=mock",
        "knowledge.upload-dir=target/test-uploads",
        "spring.datasource.url=jdbc:h2:mem:kb_doc_controller;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @MockitoBean
    private DocumentChunkStore documentChunkStore;

    private String token(String tenant) {
        return tokenIssuer.issue(new AuthPrincipal("u-" + tenant, tenant, "admin", TenantRole.ADMIN));
    }

    @BeforeEach
    void seed() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS knowledge_base (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "name TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', "
                + "chunk_size INT NOT NULL DEFAULT 800, chunk_overlap INT NOT NULL DEFAULT 80, "
                + "status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS document (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "kb_id TEXT NOT NULL, doc_type TEXT NOT NULL DEFAULT 'GENERAL', file_name TEXT NOT NULL, "
                + "object_key TEXT, status TEXT NOT NULL DEFAULT 'PENDING', error TEXT NOT NULL DEFAULT '', "
                + "chunk_count INT NOT NULL DEFAULT 0, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.update("DELETE FROM document");
        jdbc.update("MERGE INTO knowledge_base (id, tenant_id, name, description, chunk_size, chunk_overlap, status) "
                + "KEY(id) VALUES (?, ?, ?, ?, ?, ?, ?)", "kb-test", "t1", "KB", "", 800, 80, "ACTIVE");
    }

    @Test
    void uploadThenListDocuments() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "报销制度.txt", "text/plain",
                "差旅报销标准：一线城市 500 元，二线城市 300 元。".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/knowledge-bases/kb-test/documents").file(file)
                        .header("Authorization", "Bearer " + token("t1")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.chunkCount").isNumber());

        mockMvc.perform(get("/api/knowledge-bases/kb-test/documents")
                        .header("Authorization", "Bearer " + token("t1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void crossTenantUploadReturnsNotFound() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain",
                "content".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/knowledge-bases/kb-test/documents").file(file)
                        .header("Authorization", "Bearer " + token("t2")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unsupportedFileTypeReturnsBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "evil.exe", "application/octet-stream",
                new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/knowledge-bases/kb-test/documents").file(file)
                        .header("Authorization", "Bearer " + token("t1")))
                .andExpect(status().isBadRequest());
    }
}
