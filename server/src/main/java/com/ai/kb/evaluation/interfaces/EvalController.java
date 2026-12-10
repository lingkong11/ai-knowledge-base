package com.ai.kb.evaluation.interfaces;

import com.ai.kb.evaluation.application.EvaluateUseCase;
import com.ai.kb.evaluation.application.RerankComparisonUseCase;
import com.ai.kb.evaluation.domain.EvalReport;
import com.ai.kb.evaluation.domain.RerankComparison;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评估入口：返回可复跑的 Hit Rate 与失败样本报告。
 */
@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final EvaluateUseCase evaluateUseCase;
    private final RerankComparisonUseCase rerankComparisonUseCase;

    public EvalController(EvaluateUseCase evaluateUseCase, RerankComparisonUseCase rerankComparisonUseCase) {
        this.evaluateUseCase = evaluateUseCase;
        this.rerankComparisonUseCase = rerankComparisonUseCase;
    }

    @GetMapping("/report")
    public EvalReport report() {
        return evaluateUseCase.evaluate();
    }

    @GetMapping("/rerank-report")
    public RerankComparison rerankReport() {
        return rerankComparisonUseCase.compare("v1-rerank");
    }
}
