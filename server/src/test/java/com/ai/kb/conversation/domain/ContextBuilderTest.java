package com.ai.kb.conversation.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContextBuilderTest {

    private final ContextBuilder builder = new ContextBuilder();

    @Test
    void numbersEachSourceWithChunkAndDocId() {
        List<SourceRef> refs = List.of(
                new SourceRef("c1", "d1", "差旅标准：一线城市每天 500 元", 0.91, "vector"),
                new SourceRef("c2", "d2", "报销需在 30 天内提交", 0.85, "bm25"));

        String context = builder.build(refs);

        assertTrue(context.contains("[1]"), "应带编号");
        assertTrue(context.contains("[2]"), "第二条应带编号");
        assertTrue(context.contains("chunkId=c1"), "应含 chunkId");
        assertTrue(context.contains("docId=d2"), "应含 docId");
        assertTrue(context.contains("差旅标准：一线城市每天 500 元"), "应含原文");
        assertTrue(context.contains("报销需在 30 天内提交"), "应含第二条原文");
    }

    @Test
    void emptySourcesDegradeToEmptyString() {
        assertEquals("", builder.build(List.of()));
        assertEquals("", builder.build(null));
    }
}
