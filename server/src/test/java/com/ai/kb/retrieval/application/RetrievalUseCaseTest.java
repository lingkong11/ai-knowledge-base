package com.ai.kb.retrieval.application;

import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetrievalUseCaseTest {

    @Test
    void useCaseFiltersBeforeReturningCandidates() {
        List<CandidateChunk> candidates = List.of(
                new CandidateChunk("mine", "d1", "tenant-A", "kb-1", "POLICY", "可读", 0.9),
                new CandidateChunk("others", "d2", "tenant-B", "kb-1", "POLICY", "越权", 0.99));
        RetrievalUseCase useCase = new RetrievalUseCase((spec, vector) -> candidates);
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 5);

        List<RetrievedChunk> result = useCase.search(spec, "[0.1]");

        assertEquals(1, result.size());
        assertEquals("mine", result.get(0).chunkId());
        assertTrue(result.get(0).score() > 0);
    }
}
