package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.DocumentChunkDraft;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PgVectorChunkStoreTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final PgVectorChunkStore store = new PgVectorChunkStore(jdbc);

    @Test
    void saveWritesVectorLiteralAndTenantScopedSql() {
        store.save("doc-1", List.of(new DocumentChunkDraft(0, "正文", "标题", new float[]{0.1f, 0.2f})));

        verify(jdbc).update(anyString(), eq("doc-1"), eq(0), eq("标题"), eq("正文"),
                eq("[0.1,0.2]"), eq("doc-1"));
    }

    @Test
    void countByDocHandlesNullCount() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("doc-1"))).thenReturn(3);
        assertEquals(3, store.countByDoc("doc-1"));

        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("doc-2"))).thenReturn(null);
        assertEquals(0, store.countByDoc("doc-2"));
    }
}
