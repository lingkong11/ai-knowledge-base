package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStatus;
import com.ai.kb.knowledge.domain.DocumentStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

public class JdbcDocumentStore implements DocumentStore {

    private final JdbcTemplate jdbc;

    public JdbcDocumentStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(DocumentRecord doc) {
        jdbc.update("INSERT INTO document (id, tenant_id, kb_id, file_name, object_key, status, error, "
                        + "chunk_count, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                doc.id(), doc.tenantId(), doc.kbId(), doc.fileName(), doc.objectKey(), doc.status(),
                doc.error(), doc.chunkCount(), Timestamp.from(doc.createdAt()));
    }

    @Override
    public void updateStatus(String id, String tenantId, DocumentStatus status, String error, int chunkCount) {
        jdbc.update("UPDATE document SET status = ?, error = ?, chunk_count = ? WHERE id = ? AND tenant_id = ?",
                status.value(), error == null ? "" : error, chunkCount, id, tenantId);
    }

    @Override
    public Optional<DocumentRecord> findById(String id, String tenantId) {
        return jdbc.query("SELECT id, tenant_id, kb_id, file_name, object_key, status, error, chunk_count, created_at "
                        + "FROM document WHERE id = ? AND tenant_id = ?",
                (rs, rowNum) -> map(rs), id, tenantId).stream().findFirst();
    }

    @Override
    public List<DocumentRecord> listByKb(String kbId, String tenantId) {
        return jdbc.query("SELECT id, tenant_id, kb_id, file_name, object_key, status, error, chunk_count, created_at "
                        + "FROM document WHERE kb_id = ? AND tenant_id = ? ORDER BY created_at",
                (rs, rowNum) -> map(rs), kbId, tenantId);
    }

    private DocumentRecord map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new DocumentRecord(rs.getString("id"), rs.getString("tenant_id"), rs.getString("kb_id"),
                rs.getString("file_name"), rs.getString("object_key"), rs.getString("status"),
                rs.getString("error"), rs.getInt("chunk_count"), rs.getTimestamp("created_at").toInstant());
    }
}
