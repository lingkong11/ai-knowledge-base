package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.domain.GoldenCase;
import com.ai.kb.evaluation.domain.ProbeResult;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 离线探针：用 Golden Set 自带的候选序列模拟召回，无 pgvector 也能产出可复跑基线。
 * topK 截断后可见，全部候选保留在 allDocIds，用于区分 RANKED_OUT。
 */
public class OfflineEvalProbe implements Function<GoldenCase, ProbeResult> {

    private final Map<String, List<String>> candidatesByQuestion = new HashMap<>();
    private final int topK;

    public OfflineEvalProbe(List<GoldenSetLoader.CaseItem> items, int topK) {
        if (topK <= 0) {
            throw new IllegalArgumentException("评估 topK 必须大于 0");
        }
        for (GoldenSetLoader.CaseItem item : items) {
            candidatesByQuestion.put(item.question(), item.candidates());
        }
        this.topK = topK;
    }

    @Override
    public ProbeResult apply(GoldenCase goldenCase) {
        List<String> all = candidatesByQuestion.getOrDefault(goldenCase.question(), List.of());
        List<String> top = all.stream().limit(topK).toList();
        return new ProbeResult(top, all, List.of());
    }
}
