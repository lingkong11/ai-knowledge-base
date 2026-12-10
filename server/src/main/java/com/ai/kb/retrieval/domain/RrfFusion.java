package com.ai.kb.retrieval.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 倒数排名融合：只按各路名次累加，不依赖不同检索器的原始分数尺度。
 */
public class RrfFusion {

    public List<RetrievedChunk> fuse(List<List<RetrievedChunk>> rankedLists, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("RRF 的 k 必须大于 0");
        }
        Map<String, ScoredChunk> merged = new LinkedHashMap<>();
        for (List<RetrievedChunk> list : rankedLists) {
            for (int i = 0; i < list.size(); i++) {
                RetrievedChunk chunk = list.get(i);
                double contribution = 1.0 / (k + i + 1);
                ScoredChunk existing = merged.get(chunk.chunkId());
                if (existing == null) {
                    merged.put(chunk.chunkId(), new ScoredChunk(chunk, contribution));
                } else {
                    merged.put(chunk.chunkId(), existing.plus(contribution));
                }
            }
        }
        return merged.values().stream()
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .map(scored -> new RetrievedChunk(scored.chunk().chunkId(), scored.chunk().docId(),
                        scored.chunk().content(), scored.score(), scored.chunk().source()))
                .toList();
    }

    private record ScoredChunk(RetrievedChunk chunk, double score) {
        ScoredChunk plus(double delta) {
            return new ScoredChunk(chunk, score + delta);
        }
    }
}
