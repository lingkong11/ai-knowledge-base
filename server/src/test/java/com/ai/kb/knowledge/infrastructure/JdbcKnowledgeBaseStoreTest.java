package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcKnowledgeBaseStoreTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_kb_store;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    private JdbcKnowledgeBaseStore store() {
        jdbc.execute("DROP TABLE IF EXISTS knowledge_base");
        jdbc.execute("CREATE TABLE knowledge_base (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "name TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', "
                + "chunk_size INT NOT NULL DEFAULT 800, chunk_overlap INT NOT NULL DEFAULT 80, "
                + "status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        return new JdbcKnowledgeBaseStore(jdbc);
    }

    private KnowledgeBase kb(String id, String tenant) {
        return new KnowledgeBase(id, tenant, "KB-" + tenant, "desc", 800, 80,
                KnowledgeBaseStatus.ACTIVE, Instant.parse("2026-12-11T00:00:00Z"));
    }

    @Test
    void listByTenantOnlyReturnsOwnRows() {
        JdbcKnowledgeBaseStore store = store();
        store.save(kb("kb-a", "t1"));
        store.save(kb("kb-b", "t2"));

        List<KnowledgeBase> rows = store.listByTenant("t1");

        assertEquals(1, rows.size());
        assertEquals("kb-a", rows.get(0).id());
    }

    @Test
    void findByIdIsTenantScoped() {
        JdbcKnowledgeBaseStore store = store();
        store.save(kb("kb-a", "t1"));

        assertTrue(store.findById("kb-a", "t2").isEmpty());
        assertTrue(store.findById("kb-a", "t1").isPresent());
    }
}
