package com.ai.kb.conversation.application;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ContextTruncatorTest {

    private final ContextTruncator truncator = new ContextTruncator();

    @Test
    void keepsContextWhenWithinBudget() {
        ContextTruncator.Result result = truncator.fit("[1] 高分片段\n[2] 低分片段", 100);

        assertEquals("[1] 高分片段\n[2] 低分片段", result.context());
        assertFalse(result.truncated());
    }

    @Test
    void dropsLowRankedTailLines() {
        ContextTruncator.Result result = truncator.fit("[1] 高分片段\n[2] 低分片段\n[3] 更低分片段", 12);

        assertEquals("[1] 高分片段", result.context());
        assertTrue(result.truncated());
    }

    @Test
    void neverReturnsNullContext() {
        ContextTruncator.Result result = truncator.fit(null, 10);

        assertEquals("", result.context());
        assertFalse(result.truncated());
    }
}
