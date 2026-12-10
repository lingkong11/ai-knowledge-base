package com.ai.kb.shared.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CallNodeTest {

    @Test
    void hasFourBusinessNodes() {
        assertArrayEquals(new CallNode[]{CallNode.HTTP, CallNode.RETRIEVAL, CallNode.LLM, CallNode.TOOL},
                CallNode.values());
    }

    @Test
    void namesAreUpperCaseForLogging() {
        assertEquals("HTTP", CallNode.HTTP.name());
        assertEquals("RETRIEVAL", CallNode.RETRIEVAL.name());
        assertEquals("LLM", CallNode.LLM.name());
        assertEquals("TOOL", CallNode.TOOL.name());
    }
}
