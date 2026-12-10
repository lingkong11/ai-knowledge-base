package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * 评估报告：可复跑的纯值对象，同一输入产出相等报告。
 */
public record EvalReport(String datasetVersion, int sampleCount, double hitRate,
                         List<FailureCase> failures, String note) {

    public EvalReport {
        failures = failures == null ? List.of() : List.copyOf(failures);
        note = note == null ? "" : note;
    }
}
