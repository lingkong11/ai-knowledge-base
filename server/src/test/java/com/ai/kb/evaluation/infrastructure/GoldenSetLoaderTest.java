package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.application.EvaluateUseCase;
import com.ai.kb.evaluation.application.RerankComparisonUseCase;
import com.ai.kb.evaluation.domain.EvalReport;
import com.ai.kb.evaluation.domain.RerankComparison;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoldenSetLoaderTest {

    @Test
    void loadsTwentyCasesAndProducesReproducibleBaseline() {
        GoldenSetLoader.Loaded loaded = new GoldenSetLoader().load("golden-set.json");

        assertEquals("v1", loaded.version());
        assertEquals(20, loaded.cases().size());
        assertEquals(20, loaded.items().size());

        EvaluateUseCase useCase = new EvaluateUseCase(loaded.cases(),
                new OfflineEvalProbe(loaded.items(), 2), loaded.version());
        EvalReport first = useCase.evaluate();
        EvalReport second = useCase.evaluate();

        assertEquals(first, second);
        assertEquals(20, first.sampleCount());
        assertTrue(first.hitRate() > 0.0 && first.hitRate() < 1.0,
                "基线应含命中与失败样本，实际=" + first.hitRate());
        assertTrue(first.failures().size() > 0);
    }

    @Test
    void rerankComparisonOnRealGoldenSetIsReproducible() {
        GoldenSetLoader.Loaded loaded = new GoldenSetLoader().load("golden-set.json");
        Map<String, List<String>> candidates = new HashMap<>();
        for (GoldenSetLoader.CaseItem item : loaded.items()) {
            candidates.put(item.question(), item.candidates());
        }
        RerankComparisonUseCase useCase = new RerankComparisonUseCase(
                loaded.cases(), candidates, new OfflineRerankAdapter(), DocTopicCatalog::topicOf, 2);

        RerankComparison first = useCase.compare("v1");
        RerankComparison second = useCase.compare("v1");

        assertEquals(first, second);
        assertEquals(20, first.sampleCount());
        assertEquals(0.8, first.beforeHitRate(), 0.0001);
        assertEquals(0.85, first.afterHitRate(), 0.0001);
        assertEquals(2, first.improvedCases());
        assertEquals(1, first.regressedCases());
    }
}
