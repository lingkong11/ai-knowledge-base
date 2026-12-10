package com.ai.kb.knowledge.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChunkingPolicyTest {

    private final ChunkingPolicy policy = new ChunkingPolicy();

    @Test
    void splitsAtParagraphBoundaryAndCarriesOverlap() {
        String body = "第一段内容ABCDEFGHIJ。\n\n第二段内容KLMNOPQRST。\n\n第三段内容UVWXYZ0123。";

        List<DocumentChunkDraft> drafts = policy.chunk(body, "报销制度", 24, 4);

        assertEquals(3, drafts.size());
        assertEquals("报销制度", drafts.get(0).title());
        assertEquals(0, drafts.get(0).index());
        assertEquals(2, drafts.get(2).index());
        assertTrue(drafts.get(1).content().contains("第二段"));
    }

    @Test
    void overlappingTailAppearsInNextChunk() {
        String body = "甲甲乙乙丙丙丁丁戊戊己己庚庚辛辛壬壬癸癸子子丑丑寅寅卯卯。";

        List<DocumentChunkDraft> drafts = policy.chunk(body, "制度", 20, 6);

        assertTrue(drafts.size() >= 2);
        String first = drafts.get(0).content();
        String second = drafts.get(1).content();
        String tail = first.substring(first.length() - 6);
        assertTrue(second.contains(tail), "下一片应包含上一片尾部 overlap");
    }

    @Test
    void emptyBodyProducesSingleTitleOnlyChunk() {
        List<DocumentChunkDraft> drafts = policy.chunk("", "空文档", 50, 5);

        assertEquals(1, drafts.size());
        assertEquals("空文档", drafts.get(0).content());
    }
}
