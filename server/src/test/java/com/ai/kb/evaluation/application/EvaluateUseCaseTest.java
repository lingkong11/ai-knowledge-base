package com.ai.kb.evaluation.application;

import com.ai.kb.evaluation.domain.EvalReport;
import com.ai.kb.evaluation.domain.GoldenCase;
import com.ai.kb.evaluation.domain.ProbeResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluateUseCaseTest {

    @Test
    void producesSameReportOnRepeatedRuns() {
        AtomicInteger calls = new AtomicInteger();
        Function<GoldenCase, ProbeResult> probe = aCase -> {
            calls.incrementAndGet();
            boolean hit = "问题一".equals(aCase.question());
            return hit
                    ? new ProbeResult(List.of("doc-1"), List.of("doc-1"), List.of())
                    : new ProbeResult(List.of("d-other"), List.of("d-other"), List.of());
        };
        EvaluateUseCase useCase = new EvaluateUseCase(loadCases(), probe, "v1");

        EvalReport first = useCase.evaluate();
        EvalReport second = useCase.evaluate();

        assertEquals(first, second);
        assertEquals(4, calls.get());
        assertEquals(0.5, first.hitRate());
        assertEquals(1, first.failures().size());
    }

    @Test
    void reportCarriesVersionAndSampleCount() {
        EvaluateUseCase useCase = new EvaluateUseCase(loadCases(),
                aCase -> new ProbeResult(aCase.relevantDocIds(), aCase.relevantDocIds(), List.of()), "v2");

        EvalReport report = useCase.evaluate();

        assertEquals("v2", report.datasetVersion());
        assertEquals(2, report.sampleCount());
        assertEquals(1.0, report.hitRate());
        assertTrue(report.failures().isEmpty());
    }

    private static List<GoldenCase> loadCases() {
        return List.of(
                new GoldenCase("问题一", List.of("doc-1")),
                new GoldenCase("问题二", List.of("doc-2")));
    }
}
