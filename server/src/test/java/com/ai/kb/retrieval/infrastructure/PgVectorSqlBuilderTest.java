package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.SqlAndParams;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PgVectorSqlBuilderTest {

    private final PgVectorSqlBuilder builder = new PgVectorSqlBuilder();

    @Test
    void pushesAllThreeFiltersIntoWhereClause() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1", "kb-2"), List.of("POLICY"), 5);
        SqlAndParams sql = builder.build(spec, "[0.1,0.2]");

        assertTrue(sql.sql().contains("WHERE tenant_id = ?"));
        assertTrue(sql.sql().contains("kb_id = ANY(?::text[])"));
        assertTrue(sql.sql().contains("doc_type = ANY(?::text[])"));
        assertTrue(sql.sql().contains("ORDER BY embedding <=> ?::vector"));
        assertTrue(sql.sql().contains("LIMIT ?"));
        assertFalse(sql.sql().contains("/*filter*/"));
    }

    @Test
    void bindsTenantFirstAndVectorTwice() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 5);
        SqlAndParams result = builder.build(spec, "[0.1,0.2]");

        List<Object> params = result.params();
        assertEquals(6, params.size());
        assertEquals("[0.1,0.2]", params.get(0));
        assertEquals("tenant-A", params.get(1));
        assertEquals(List.of("kb-1"), params.get(2));
        assertEquals(List.of("POLICY"), params.get(3));
        assertEquals("[0.1,0.2]", params.get(4));
        assertEquals(5, params.get(5));
    }

    @Test
    void emptyKbAndDocTypeOmitNarrowingConditions() {
        FilterSpec spec = new FilterSpec("tenant-A", List.of(), List.of(), 3);
        SqlAndParams result = builder.build(spec, "[0.1]");

        assertFalse(result.sql().contains("kb_id = ANY"));
        assertFalse(result.sql().contains("doc_type = ANY"));
        assertTrue(result.sql().contains("WHERE tenant_id = ?"));
        assertEquals(4, result.params().size());
        assertEquals("tenant-A", result.params().get(1));
    }

    @Test
    void rejectsInvalidSpec() {
        assertFalse(builder.build(new FilterSpec("tenant-A", List.of(), List.of(), 1), "[]").sql().isBlank());
    }
}
