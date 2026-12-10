package com.ai.kb.evaluation.application;

import com.ai.kb.evaluation.domain.EvalReport;
import com.ai.kb.evaluation.domain.FailureCase;
import com.ai.kb.evaluation.domain.FailureCategory;
import com.ai.kb.evaluation.domain.FailureClassifier;
import com.ai.kb.evaluation.domain.GoldenCase;
import com.ai.kb.evaluation.domain.HitRateCalculator;
import com.ai.kb.evaluation.domain.ProbeResult;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * 评估用例：对每个 Golden Case 探测一次，汇总 Hit Rate 与失败样本。
 */
public class EvaluateUseCase {

    private final List<GoldenCase> cases;
    private final Function<GoldenCase, ProbeResult> probe;
    private final String datasetVersion;
    private final HitRateCalculator calculator = new HitRateCalculator();
    private final FailureClassifier classifier = new FailureClassifier();

    public EvaluateUseCase(List<GoldenCase> cases, Function<GoldenCase, ProbeResult> probe, String datasetVersion) {
        this.cases = List.copyOf(cases);
        this.probe = probe;
        this.datasetVersion = datasetVersion;
    }

    public EvalReport evaluate() {
        List<List<String>> retrieved = new ArrayList<>();
        List<FailureCase> failures = new ArrayList<>();
        for (GoldenCase goldenCase : cases) {
            ProbeResult result = probe.apply(goldenCase);
            retrieved.add(result.topDocIds());
            if (!classifier.isHit(goldenCase, result)) {
                FailureCategory category = classifier.classify(goldenCase, result);
                failures.add(new FailureCase(goldenCase.question(), category, detail(goldenCase, result, category)));
            }
        }
        return new EvalReport(datasetVersion, cases.size(), calculator.rate(cases, retrieved), failures, "topK 命中口径");
    }

    private static String detail(GoldenCase goldenCase, ProbeResult result, FailureCategory category) {
        return "期望=" + goldenCase.relevantDocIds() + " 可见=" + result.topDocIds()
                + " 全部=" + result.allDocIds() + " 过滤=" + result.filteredOutDocIds() + " 归因=" + category;
    }
}
