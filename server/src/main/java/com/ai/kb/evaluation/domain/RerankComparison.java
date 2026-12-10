package com.ai.kb.evaluation.domain;

/**
 * Rerank 前后 Hit Rate 对比报告；同输入两次运行产出相等值。
 */
public record RerankComparison(String datasetVersion, int sampleCount,
                               double beforeHitRate, double afterHitRate,
                               int improvedCases, int regressedCases) {
}
