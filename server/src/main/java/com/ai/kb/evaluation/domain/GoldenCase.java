package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * 评估样本：问题与应命中的文档集合。
 */
public record GoldenCase(String question, List<String> relevantDocIds) {

    public GoldenCase {
        relevantDocIds = relevantDocIds == null ? List.of() : List.copyOf(relevantDocIds);
    }
}
