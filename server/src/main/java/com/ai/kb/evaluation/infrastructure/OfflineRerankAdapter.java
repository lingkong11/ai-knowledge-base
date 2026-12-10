package com.ai.kb.evaluation.infrastructure;

import com.ai.kb.evaluation.domain.RankedDoc;
import com.ai.kb.evaluation.domain.RerankCandidate;
import com.ai.kb.evaluation.domain.RerankPort;

import java.util.Comparator;
import java.util.List;

/**
 * 离线重排：用查询与候选文本的二元字组重叠数当分数，无网络可复跑。
 * 不读标注答案，只按文本相关性打分，保证评估不被答案污染。
 */
public class OfflineRerankAdapter implements RerankPort {

    @Override
    public List<RankedDoc> rerank(String query, List<RerankCandidate> candidates, int topN) {
        if (topN <= 0) {
            throw new IllegalArgumentException("Rerank topN 必须大于 0");
        }
        List<String> queryBigrams = bigrams(query == null ? "" : query);
        return candidates.stream()
                .map(candidate -> new RankedDoc(candidate.docId(), overlap(queryBigrams, candidate.text())))
                .sorted(Comparator.comparingDouble(RankedDoc::score).reversed()
                        .thenComparing(RankedDoc::docId))
                .limit(topN)
                .toList();
    }

    private static double overlap(List<String> queryBigrams, String text) {
        List<String> textBigrams = bigrams(text);
        int hits = 0;
        for (String gram : queryBigrams) {
            if (textBigrams.contains(gram)) {
                hits++;
            }
        }
        return queryBigrams.isEmpty() ? 0.0 : (double) hits / queryBigrams.size();
    }

    private static List<String> bigrams(String value) {
        String normalized = value.replaceAll("\\s+", "");
        if (normalized.length() < 2) {
            return List.of();
        }
        return java.util.stream.IntStream.range(0, normalized.length() - 1)
                .mapToObj(i -> normalized.substring(i, i + 2))
                .toList();
    }
}
