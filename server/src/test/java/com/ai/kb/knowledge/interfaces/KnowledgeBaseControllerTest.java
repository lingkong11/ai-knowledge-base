package com.ai.kb.knowledge.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-controller-test-secret-at-least-32-bytes",
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_kb_controller;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class KnowledgeBaseControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @Autowired
    private TenantResolver tenantResolver;

    private String token(String tenant) {
        return tokenIssuer.issue(new AuthPrincipal("u-" + tenant, tenant, "admin", TenantRole.ADMIN));
    }

    @BeforeEach
    void createTables() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS knowledge_base (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "name TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', "
                + "chunk_size INT NOT NULL DEFAULT 800, chunk_overlap INT NOT NULL DEFAULT 80, "
                + "status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
    }

    @Test
    void createListAndGetAreTenantScoped() throws Exception {
        String created = mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + token("t1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"产品文档\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenantId").value("t1"))
                .andExpect(jsonPath("$.chunkSize").value(800))
                .andReturn().getResponse().getContentAsString();
        String id = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/knowledge-bases").header("Authorization", "Bearer " + token("t1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get("/api/knowledge-bases").header("Authorization", "Bearer " + token("t2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token("t2")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token("t1")))
                .andExpect(status().isOk());
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + token("t1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
