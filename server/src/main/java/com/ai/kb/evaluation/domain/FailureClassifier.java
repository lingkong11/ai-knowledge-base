package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * 按召回→权限→排序的顺序归因，先命中的环节即失败原因。
 */
public class FailureClassifier {

    public FailureCategory classify(GoldenCase goldenCase, ProbeResult probe) {
        List<String> relevant = goldenCase.relevantDocIds();
        if (probe.allDocIds().stream().noneMatch(relevant::contains)) {
            return FailureCategory.NO_RECALL;
        }
        if (probe.filteredOutDocIds().stream().anyMatch(relevant::contains)) {
            return FailureCategory.FILTERED;
        }
        return FailureCategory.RANKED_OUT;
    }

    public boolean isHit(GoldenCase goldenCase, ProbeResult probe) {
        return probe.topDocIds().stream().anyMatch(goldenCase.relevantDocIds()::contains);
    }
}
