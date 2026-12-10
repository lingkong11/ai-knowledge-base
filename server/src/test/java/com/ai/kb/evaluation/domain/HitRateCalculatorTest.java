package com.ai.kb.evaluation.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HitRateCalculatorTest {

    private final HitRateCalculator calculator = new HitRateCalculator();

    @Test
    void countsCaseAsHitWhenAnyRelevantDocInTopK() {
        List<GoldenCase> cases = List.of(
                new GoldenCase("问题一", List.of("doc-1", "doc-2")),
                new GoldenCase("问题二", List.of("doc-3")));
        List<List<String>> retrieved = List.of(
                List.of("d-other", "doc-2"),
                List.of("doc-3"));

        assertEquals(1.0, calculator.rate(cases, retrieved));
    }

    @Test
    void countsMissWhenNoRelevantDocInTopK() {
        List<GoldenCase> cases = List.of(
                new GoldenCase("问题一", List.of("doc-1")),
                new GoldenCase("问题二", List.of("doc-2")));
        List<List<String>> retrieved = List.of(
                List.of("d-other"),
                List.of("doc-2"));

        assertEquals(0.5, calculator.rate(cases, retrieved));
    }

    @Test
    void emptyRecallCountsAsMiss() {
        List<GoldenCase> cases = List.of(
                new GoldenCase("问题一", List.of("doc-1")),
                new GoldenCase("问题二", List.of("doc-2")));

        assertEquals(0.0, calculator.rate(cases, List.of(List.of(), List.of())));
    }

    @Test
    void emptyDatasetIsZero() {
        assertEquals(0.0, calculator.rate(List.of(), List.of()));
    }
}
