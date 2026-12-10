package com.ai.kb.evaluation.application;

import com.ai.kb.evaluation.domain.GoldenCase;
import com.ai.kb.evaluation.domain.RankedDoc;
import com.ai.kb.evaluation.domain.RerankCandidate;
import com.ai.kb.evaluation.domain.RerankComparison;
import com.ai.kb.evaluation.domain.RerankPort;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RerankComparisonTest {

    private final List<GoldenCase> cases = List.of(
            new GoldenCase("差旅标准", List.of("doc-travel")),
            new GoldenCase("发票丢失", List.of("doc-invoice")));

    private final Map<String, List<String>> candidates = new HashMap<>();

    RerankComparisonTest() {
        candidates.put("差旅标准", List.of("doc-x", "doc-travel"));
        // relevant 在第 3 位，topK=2 时 before 漏召回 → Rerank 把它提前
        candidates.put("发票丢失", List.of("doc-x", "doc-y", "doc-invoice"));
    }

    @Test
    void reportsBeforeAndAfterHitRates() {
        RerankPort port = (query, input, topN) -> input.stream()
                .sorted((a, b) -> Boolean.compare(isRelevant(query, b.docId()), isRelevant(query, a.docId())))
                .map(c -> new RankedDoc(c.docId(), 1.0))
                .limit(topN).toList();

        RerankComparison result = useCase(port).compare("v1");

        assertEquals("v1", result.datasetVersion());
        assertEquals(2, result.sampleCount());
        assertEquals(0.5, result.beforeHitRate(), 0.0001);
        assertEquals(1.0, result.afterHitRate(), 0.0001);
        assertEquals(1, result.improvedCases());
        assertEquals(0, result.regressedCases());
    }

    @Test
    void deterministicAcrossRuns() {
        RerankComparisonUseCase useCase = useCase((query, input, topN) -> input.stream()
                .map(c -> new RankedDoc(c.docId(), 0.5)).limit(topN).toList());
        assertEquals(useCase.compare("v1"), useCase.compare("v1"));
    }

    @Test
    void noImprovementWhenRerankKeepsOrder() {
        RerankComparison result = useCase((query, input, topN) -> input.stream()
                .map(c -> new RankedDoc(c.docId(), 0.5)).limit(topN).toList()).compare("v1");
        assertEquals(result.beforeHitRate(), result.afterHitRate(), 0.0001);
        assertEquals(0, result.improvedCases());
    }

    private RerankComparisonUseCase useCase(RerankPort port) {
        return new RerankComparisonUseCase(cases, candidates, port, docId -> docId, 2);
    }

    private static boolean isRelevant(String question, String docId) {
        return question.contains("差旅") ? docId.equals("doc-travel") : docId.equals("doc-invoice");
    }
}
