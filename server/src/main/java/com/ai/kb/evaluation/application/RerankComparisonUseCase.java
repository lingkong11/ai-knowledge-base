package com.ai.kb.evaluation.application;

import com.ai.kb.evaluation.domain.GoldenCase;
import com.ai.kb.evaluation.domain.HitRateCalculator;
import com.ai.kb.evaluation.domain.RankedDoc;
import com.ai.kb.evaluation.domain.RerankCandidate;
import com.ai.kb.evaluation.domain.RerankComparison;
import com.ai.kb.evaluation.domain.RerankPort;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 对同一 Golden Set 计算 Rerank 前后的 Hit Rate 与逐例改善/退化数。
 */
public class RerankComparisonUseCase {

    private final List<GoldenCase> cases;
    private final Map<String, List<String>> candidatesByQuestion;
    private final RerankPort rerankPort;
    private final Function<String, String> textResolver;
    private final int topK;
    private final HitRateCalculator calculator = new HitRateCalculator();

    public RerankComparisonUseCase(List<GoldenCase> cases,
                                   Map<String, List<String>> candidatesByQuestion,
                                   RerankPort rerankPort,
                                   Function<String, String> textResolver,
                                   int topK) {
        if (topK <= 0) {
            throw new IllegalArgumentException("评估 topK 必须大于 0");
        }
        this.cases = List.copyOf(cases);
        this.candidatesByQuestion = Map.copyOf(candidatesByQuestion);
        this.rerankPort = rerankPort;
        this.textResolver = textResolver;
        this.topK = topK;
    }

    public RerankComparison compare(String datasetVersion) {
        List<List<String>> before = new ArrayList<>();
        List<List<String>> after = new ArrayList<>();
        int improved = 0;
        int regressed = 0;
        for (GoldenCase goldenCase : cases) {
            List<String> candidates = candidatesByQuestion.getOrDefault(goldenCase.question(), List.of());
            List<String> beforeTop = candidates.stream().limit(topK).toList();
            before.add(beforeTop);

            List<RerankCandidate> input = candidates.stream()
                    .map(docId -> new RerankCandidate(docId, textResolver.apply(docId)))
                    .toList();
            int rerankTopN = Math.max(topK, input.size());
            List<String> afterTop = rerankPort.rerank(goldenCase.question(), input, rerankTopN).stream()
                    .map(RankedDoc::docId).limit(topK).toList();
            after.add(afterTop);

            boolean wasHit = isHit(goldenCase, beforeTop);
            boolean nowHit = isHit(goldenCase, afterTop);
            if (nowHit && !wasHit) {
                improved++;
            } else if (wasHit && !nowHit) {
                regressed++;
            }
        }
        return new RerankComparison(datasetVersion, cases.size(),
                calculator.rate(cases, before), calculator.rate(cases, after),
                improved, regressed);
    }

    private static boolean isHit(GoldenCase goldenCase, List<String> retrieved) {
        return retrieved.stream().anyMatch(goldenCase.relevantDocIds()::contains);
    }
}
