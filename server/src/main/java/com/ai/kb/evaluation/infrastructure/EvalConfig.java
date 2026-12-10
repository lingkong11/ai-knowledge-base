package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.application.EvaluateUseCase;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
}
