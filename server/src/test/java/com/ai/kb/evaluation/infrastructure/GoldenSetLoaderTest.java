package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.application.EvaluateUseCase;
import com.ai.kb.evaluation.domain.EvalReport;
import org.junit.jupiter.api.Test;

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
}
