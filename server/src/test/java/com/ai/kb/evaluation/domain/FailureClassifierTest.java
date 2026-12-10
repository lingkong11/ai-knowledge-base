package com.ai.kb.evaluation.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FailureClassifierTest {

    private final FailureClassifier classifier = new FailureClassifier();

    @Test
    void classifiesNoRecallWhenRelevantAbsentFromAllCandidates() {
        ProbeResult probe = new ProbeResult(List.of("d-other"), List.of("d-other"), List.of());

        FailureCategory category = classifier.classify(
                new GoldenCase("问题", List.of("doc-1")), probe);

        assertEquals(FailureCategory.NO_RECALL, category);
    }

    @Test
    void classifiesFilteredWhenRelevantRemovedByPermission() {
        ProbeResult probe = new ProbeResult(List.of("d-other"), List.of("doc-1"), List.of("doc-1"));

        FailureCategory category = classifier.classify(
                new GoldenCase("问题", List.of("doc-1")), probe);

        assertEquals(FailureCategory.FILTERED, category);
    }

    @Test
    void classifiesRankedOutWhenRelevantRetrievedButNotInTopK() {
        ProbeResult probe = new ProbeResult(List.of("d-1", "d-2"), List.of("d-1", "d-2", "doc-1"), List.of());

        FailureCategory category = classifier.classify(
                new GoldenCase("问题", List.of("doc-1")), probe);

        assertEquals(FailureCategory.RANKED_OUT, category);
    }
}
