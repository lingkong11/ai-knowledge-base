package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.SqlAndParams;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Bm25SqlBuilderTest {

    private final Bm25SqlBuilder builder = new Bm25SqlBuilder();

    @Test
    void usesTsqueryAndTsRankWithPermissionPushdown() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 5);
        SqlAndParams built = builder.build(spec, "差旅 报销");

        assertTrue(built.sql().contains("websearch_to_tsquery('simple', ?)"));
        assertTrue(built.sql().contains("ts_rank("));
        assertTrue(built.sql().contains("search_vector @@ websearch_to_tsquery"));
        assertTrue(built.sql().contains("AND tenant_id = ?"));
        assertTrue(built.sql().contains("kb_id = ANY(?::text[])"));
        assertTrue(built.sql().contains("doc_type = ANY(?::text[])"));
        assertTrue(built.sql().contains("ORDER BY score DESC LIMIT ?"));
    }

    @Test
    void bindsQueryTwiceTenantThenFilters() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 7);
        SqlAndParams built = builder.build(spec, "差旅 报销");

        List<Object> params = built.params();
        assertEquals(6, params.size());
        assertEquals("差旅 报销", params.get(0));
        assertEquals("差旅 报销", params.get(1));
        assertEquals("tenant-A", params.get(2));
        assertEquals(List.of("kb-1"), params.get(3));
        assertEquals(List.of("POLICY"), params.get(4));
        assertEquals(7, params.get(5));
    }

    @Test
    void emptyListsOmitNarrowingConditions() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of(), List.of(), 3);
        SqlAndParams built = builder.build(spec, "关键词");

        assertFalse(built.sql().contains("kb_id = ANY"));
        assertFalse(built.sql().contains("doc_type = ANY"));
        assertEquals(4, built.params().size());
    }
}
