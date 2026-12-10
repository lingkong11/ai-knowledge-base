package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * Hit Rate = topK 内命中任一相关文档的案例数 / 样本数。
 */
public class HitRateCalculator {

    public double rate(List<GoldenCase> cases, List<List<String>> retrievedDocIds) {
        if (cases.isEmpty()) {
            return 0.0;
        }
        int hits = 0;
        int count = Math.min(cases.size(), retrievedDocIds.size());
        for (int i = 0; i < count; i++) {
            List<String> relevant = cases.get(i).relevantDocIds();
            if (retrievedDocIds.get(i).stream().anyMatch(relevant::contains)) {
                hits++;
            }
        }
        return round(hits / (double) cases.size());
    }

    private static double round(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
