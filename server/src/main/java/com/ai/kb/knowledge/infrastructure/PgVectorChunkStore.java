package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.DocumentChunkDraft;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * pgvector 切片存储：以 (doc_id, chunk_index) 为幂等键，重跑只更新。
 */
public class PgVectorChunkStore implements DocumentChunkStore {

    private final JdbcTemplate jdbc;

    public PgVectorChunkStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String docId, List<DocumentChunkDraft> drafts) {
        String sql = "INSERT INTO document_chunk (doc_id, tenant_id, kb_id, doc_type, chunk_index, title, content, embedding) "
                + "SELECT ?, d.tenant_id, d.kb_id, d.doc_type, ?, ?, ?, ?::vector FROM document d WHERE d.id = ? "
                + "ON CONFLICT (doc_id, chunk_index) DO UPDATE SET "
                + "content = EXCLUDED.content, title = EXCLUDED.title, embedding = EXCLUDED.embedding";
        for (DocumentChunkDraft draft : drafts) {
            jdbc.update(sql, docId, draft.index(), draft.title(), draft.content(), toVector(draft.embedding()), docId);
        }
    }

    @Override
    public int countByDoc(String docId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM document_chunk WHERE doc_id = ?", Integer.class, docId);
        return count == null ? 0 : count;
    }

    private static String toVector(float[] values) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(values[i]);
        }
        return builder.append(']').toString();
    }
}
