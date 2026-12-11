package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStatus;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcDocumentStoreTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_doc_store;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    private JdbcDocumentStore store() {
        jdbc.execute("DROP TABLE IF EXISTS document");
        jdbc.execute("CREATE TABLE document (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "kb_id TEXT NOT NULL, file_name TEXT NOT NULL, object_key TEXT, "
                + "status TEXT NOT NULL, error TEXT NOT NULL DEFAULT '', chunk_count INT NOT NULL DEFAULT 0, "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        return new JdbcDocumentStore(jdbc);
    }

    @Test
    void saveFindUpdateAndTenantScopedList() {
        JdbcDocumentStore store = store();
        store.save(new DocumentRecord("doc-1", "t1", "kb-1", "a.txt", "key",
                DocumentStatus.PENDING.value(), "", 0, Instant.parse("2026-12-11T00:00:00Z")));
        store.save(new DocumentRecord("doc-2", "t2", "kb-1", "b.txt", "key",
                DocumentStatus.PENDING.value(), "", 0, Instant.parse("2026-12-11T00:00:00Z")));

        assertTrue(store.findById("doc-1", "t2").isEmpty());
        assertEquals("a.txt", store.findById("doc-1", "t1").orElseThrow().fileName());

        store.updateStatus("doc-1", "t1", DocumentStatus.COMPLETED, "", 4);
        assertEquals(DocumentStatus.COMPLETED.value(), store.findById("doc-1", "t1").orElseThrow().status());
        assertEquals(4, store.findById("doc-1", "t1").orElseThrow().chunkCount());

        List<DocumentRecord> rows = store.listByKb("kb-1", "t1");
        assertEquals(1, rows.size());
        assertEquals("doc-1", rows.get(0).id());
    }
}
