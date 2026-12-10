package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionPreFilterTest {

    private final PermissionPreFilter filter = new PermissionPreFilter();

    @Test
    void dropsChunksFromOtherTenantsAndKb() {
        List<CandidateChunk> candidates = List.of(
                new CandidateChunk("c1", "d1", "tenant-A", "kb-1", "POLICY", "同租户同库", 0.9),
                new CandidateChunk("c2", "d2", "tenant-B", "kb-1", "POLICY", "跨租户", 0.95),
                new CandidateChunk("c3", "d3", "tenant-A", "kb-2", "POLICY", "跨知识库", 0.88),
                new CandidateChunk("c4", "d4", "tenant-A", "kb-1", "MANUAL", "跨文档类型", 0.87));
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 5);

        List<RetrievedChunk> kept = filter.apply(candidates, spec);

        assertEquals(1, kept.size());
        assertEquals("c1", kept.get(0).chunkId());
    }

    @Test
    void emptyListsDoNotNarrowTheFilter() {
        List<CandidateChunk> candidates = List.of(
                new CandidateChunk("c1", "d1", "tenant-A", "kb-1", "POLICY", "甲", 0.9),
                new CandidateChunk("c2", "d2", "tenant-A", "kb-2", "MANUAL", "乙", 0.8));
        FilterSpec spec = new FilterSpec("tenant-A", List.of(), List.of(), 5);

        List<RetrievedChunk> kept = filter.apply(candidates, spec);

        assertEquals(2, kept.size());
    }

    @Test
    void keepsTopKHighScoresAfterFiltering() {
        List<CandidateChunk> candidates = List.of(
                new CandidateChunk("c1", "d1", "tenant-A", "kb-1", "POLICY", "甲", 0.9),
                new CandidateChunk("c2", "d2", "tenant-A", "kb-1", "POLICY", "乙", 0.8),
                new CandidateChunk("c3", "d3", "tenant-A", "kb-1", "POLICY", "丙", 0.7));
        FilterSpec spec = new FilterSpec("tenant-A", List.of(), List.of(), 2);

        List<RetrievedChunk> kept = filter.apply(candidates, spec);

        assertEquals(2, kept.size());
        assertTrue(kept.get(0).score() >= kept.get(1).score());
    }
}
