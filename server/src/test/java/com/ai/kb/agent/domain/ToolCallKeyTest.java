package com.ai.kb.agent.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ToolCallKeyTest {

    @Test
    void normalizesJsonKeyOrder() {
        ToolCallKey a = ToolCallKey.of("leave_apply", "{\"days\":3,\"reason\":\"年假\"}");
        ToolCallKey b = ToolCallKey.of("leave_apply", "{\"reason\":\"年假\",\"days\":3}");

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void differentToolOrArgsAreDifferentKeys() {
        ToolCallKey a = ToolCallKey.of("leave_apply", "{\"days\":3}");
        ToolCallKey b = ToolCallKey.of("kb_search", "{\"days\":3}");
        ToolCallKey c = ToolCallKey.of("leave_apply", "{\"days\":4}");

        assertNotEquals(a, b);
        assertNotEquals(a, c);
    }

    @Test
    void stripsWhitespace() {
        assertEquals(ToolCallKey.of("t", "{ \"a\" : 1 }"), ToolCallKey.of("t", "{\"a\":1}"));
    }
}
