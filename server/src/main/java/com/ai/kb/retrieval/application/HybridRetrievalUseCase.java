package com.ai.kb.retrieval.application;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.retrieval.domain.RrfFusion;
import com.ai.kb.retrieval.domain.VectorLiteral;
import com.ai.kb.retrieval.infrastructure.PermissionPreFilter;

import java.util.List;
import java.util.function.BiFunction;

/**
 * 混合检索用例：两路召回各自过滤后按名次融合。
 */
public class HybridRetrievalUseCase {

    private final BiFunction<FilterSpec, String, List<CandidateChunk>> bm25Query;
    private final BiFunction<FilterSpec, String, List<CandidateChunk>> vectorQuery;
    private final EmbedPort embedPort;
    private final PermissionPreFilter preFilter;
    private final RrfFusion fusion;
    private final int k;

    public HybridRetrievalUseCase(BiFunction<FilterSpec, String, List<CandidateChunk>> bm25Query,
                                  BiFunction<FilterSpec, String, List<CandidateChunk>> vectorQuery,
                                  EmbedPort embedPort, PermissionPreFilter preFilter,
                                  RrfFusion fusion, int k) {
        if (k <= 0) {
            throw new IllegalArgumentException("RRF 的 k 必须大于 0");
        }
        this.bm25Query = bm25Query;
        this.vectorQuery = vectorQuery;
        this.embedPort = embedPort;
        this.preFilter = preFilter;
        this.fusion = fusion;
        this.k = k;
    }

    public List<RetrievedChunk> search(FilterSpec spec, String question) {
        List<RetrievedChunk> keywordHits = preFilter.apply(bm25Query.apply(spec, question), spec);
        String vector = VectorLiteral.from(embedPort.embed(List.of(question)).get(0));
        List<RetrievedChunk> vectorHits = preFilter.apply(vectorQuery.apply(spec, vector), spec);
        return fusion.fuse(List.of(keywordHits, vectorHits), k);
    }
}
