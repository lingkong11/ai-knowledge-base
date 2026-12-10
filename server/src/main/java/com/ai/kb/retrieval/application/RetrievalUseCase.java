package com.ai.kb.retrieval.application;

import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.retrieval.infrastructure.PermissionPreFilter;

import java.util.List;
import java.util.function.BiFunction;

/**
 * 检索用例：带过滤条件查询候选，再做权限二次校验。过滤策略可替换。
 */
public class RetrievalUseCase {

    private final BiFunction<FilterSpec, String, List<CandidateChunk>> candidateQuery;
    private final PermissionPreFilter preFilter;

    public RetrievalUseCase(BiFunction<FilterSpec, String, List<CandidateChunk>> candidateQuery) {
        this(candidateQuery, new PermissionPreFilter());
    }

    public RetrievalUseCase(BiFunction<FilterSpec, String, List<CandidateChunk>> candidateQuery,
                            PermissionPreFilter preFilter) {
        this.candidateQuery = candidateQuery;
        this.preFilter = preFilter;
    }

    public List<RetrievedChunk> search(FilterSpec spec, String queryVectorLiteral) {
        List<CandidateChunk> candidates = candidateQuery.apply(spec, queryVectorLiteral);
        return preFilter.apply(candidates, spec);
    }
}
