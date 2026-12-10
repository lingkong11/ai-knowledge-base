package com.ai.kb.evaluation.domain;

import com.ai.kb.evaluation.infrastructure.OfflineRerankAdapter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OfflineRerankAdapterTest {

    private final OfflineRerankAdapter adapter = new OfflineRerankAdapter();

    @Test
    void rerankOnlyReordersNeverDropsCandidates() {
        List<RerankCandidate> input = List.of(
                new RerankCandidate("doc-x", "doc-x"),
                new RerankCandidate("doc-travel", "doc-travel"),
                new RerankCandidate("doc-y", "doc-y"));

        List<RankedDoc> result = adapter.rerank("差旅报销标准", input, 3);

        assertEquals(3, result.size());
        assertTrue(result.stream().anyMatch(r -> r.docId().equals("doc-travel")));
        assertTrue(result.stream().anyMatch(r -> r.docId().equals("doc-x")));
        assertTrue(result.stream().anyMatch(r -> r.docId().equals("doc-y")));
    }

    @Test
    void relevantDocMovesToFrontByQueryTokenOverlap() {
        List<RerankCandidate> input = List.of(
                new RerankCandidate("doc-x", "无关内容"),
                new RerankCandidate("doc-travel", "差旅报销标准住宿上限"),
                new RerankCandidate("doc-y", "另外的内容"));

        List<RankedDoc> result = adapter.rerank("差旅报销标准", input, 3);

        assertEquals("doc-travel", result.get(0).docId());
        assertTrue(result.get(0).score() > result.get(1).score());
    }

    @Test
    void topNCapsReturnedCount() {
        List<RerankCandidate> input = List.of(
                new RerankCandidate("a", "a"), new RerankCandidate("b", "b"),
                new RerankCandidate("c", "c"), new RerankCandidate("d", "d"));

        assertEquals(2, adapter.rerank("q", input, 2).size());
    }

    @Test
    void rejectsNonPositiveTopN() {
        assertThrows(IllegalArgumentException.class,
                () -> adapter.rerank("q", List.of(new RerankCandidate("a", "a")), 0));
    }

    @Test
    void deterministicAcrossRuns() {
        List<RerankCandidate> input = List.of(
                new RerankCandidate("b", "乙"), new RerankCandidate("a", "甲"),
                new RerankCandidate("c", "丙"));
        assertEquals(adapter.rerank("甲", input, 3), adapter.rerank("甲", input, 3));
    }
}
