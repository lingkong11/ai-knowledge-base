package com.ai.kb.evaluation.domain;

import java.util.List;

/**
 * 重排端口：只改变顺序，不改变候选集合。
 */
public interface RerankPort {

    List<RankedDoc> rerank(String query, List<RerankCandidate> candidates, int topN);
}
