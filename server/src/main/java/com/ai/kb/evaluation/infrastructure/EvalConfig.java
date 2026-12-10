package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.application.EvaluateUseCase;
import com.ai.kb.evaluation.application.RerankComparisonUseCase;
import com.ai.kb.evaluation.domain.RerankPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 评估装配：从 classpath 的 Golden Set 构造离线探针与评估用例。
 */
@Configuration
public class EvalConfig {

    @Bean
    public EvaluateUseCase evaluateUseCase() {
        GoldenSetLoader.Loaded loaded = new GoldenSetLoader().load("golden-set.json");
        return new EvaluateUseCase(loaded.cases(), new OfflineEvalProbe(loaded.items(), 2), loaded.version());
    }

    @Bean
    public RerankComparisonUseCase rerankComparisonUseCase(RerankPort rerankPort) {
        GoldenSetLoader.Loaded loaded = new GoldenSetLoader().load("golden-set.json");
        Map<String, List<String>> candidates = new HashMap<>();
        for (GoldenSetLoader.CaseItem item : loaded.items()) {
            candidates.put(item.question(), item.candidates());
        }
        return new RerankComparisonUseCase(loaded.cases(), candidates, rerankPort,
                DocTopicCatalog::topicOf, 2);
    }

    @Bean
    public RerankPort rerankPort() {
        return new OfflineRerankAdapter();
    }
}
