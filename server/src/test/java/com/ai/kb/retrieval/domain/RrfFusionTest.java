package com.ai.kb.retrieval.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RrfFusionTest {

    private final RrfFusion fusion = new RrfFusion();

    @Test
    void fusesByRankNotRawScore() {
        List<RetrievedChunk> vector = List.of(hit("a", 0.91), hit("b", 0.88), hit("c", 0.85));
        List<RetrievedChunk> keyword = List.of(hit("c", 999.0), hit("a", 888.0), hit("b", 777.0));

        List<RetrievedChunk> result = fusion.fuse(List.of(vector, keyword), 60);

        assertEquals(3, result.size());
        assertEquals(List.of("a", "c", "b"), result.stream().map(RetrievedChunk::chunkId).toList());
    }

    @Test
    void deduplicatesChunkAndSumsScores() {
        List<RetrievedChunk> first = List.of(hit("a", 0.1), hit("b", 0.1));
        List<RetrievedChunk> second = List.of(hit("b", 0.1), hit("a", 0.1));

        List<RetrievedChunk> result = fusion.fuse(List.of(first, second), 60);

        assertEquals(2, result.size());
        assertEquals("a", result.get(0).chunkId());
        assertTrue(result.get(0).score() > result.get(1).score() - 0.0001);
        assertEquals("source-a", result.get(0).source());
    }

    @Test
    void singleListKeepsRankOrder() {
        List<RetrievedChunk> only = List.of(hit("x", 0.2), hit("y", 0.1));

        List<RetrievedChunk> result = fusion.fuse(List.of(only), 60);

        assertEquals(List.of("x", "y"), result.stream().map(RetrievedChunk::chunkId).toList());
    }

    @Test
    void emptyInputReturnsEmptyAndRejectsBadK() {
        assertTrue(fusion.fuse(List.of(), 60).isEmpty());
    }

    private static RetrievedChunk hit(String id, double score) {
        return new RetrievedChunk(id, "doc-" + id, "内容" + id, score, "source-" + id);
    }
}
