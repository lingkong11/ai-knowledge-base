package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStatus;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

public class JdbcKnowledgeBaseStore implements KnowledgeBaseStore {

    private final JdbcTemplate jdbc;

    public JdbcKnowledgeBaseStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(KnowledgeBase kb) {
        jdbc.update("INSERT INTO knowledge_base "
                        + "(id, tenant_id, name, description, chunk_size, chunk_overlap, status, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                kb.id(), kb.tenantId(), kb.name(), kb.description(), kb.chunkSize(), kb.chunkOverlap(),
                kb.status().value(), Timestamp.from(kb.createdAt()));
    }

    @Override
    public Optional<KnowledgeBase> findById(String id, String tenantId) {
        return jdbc.query("SELECT id, tenant_id, name, description, chunk_size, chunk_overlap, status, created_at "
                        + "FROM knowledge_base WHERE id = ? AND tenant_id = ?",
                (rs, rowNum) -> map(rs), id, tenantId).stream().findFirst();
    }

    @Override
    public List<KnowledgeBase> listByTenant(String tenantId) {
        return jdbc.query("SELECT id, tenant_id, name, description, chunk_size, chunk_overlap, status, created_at "
                + "FROM knowledge_base WHERE tenant_id = ? ORDER BY created_at", (rs, rowNum) -> map(rs), tenantId);
    }

    private KnowledgeBase map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new KnowledgeBase(rs.getString("id"), rs.getString("tenant_id"), rs.getString("name"),
                rs.getString("description"), rs.getInt("chunk_size"), rs.getInt("chunk_overlap"),
                KnowledgeBaseStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant());
    }
}
