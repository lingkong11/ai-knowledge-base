package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;

import java.util.Comparator;
import java.util.List;

/**
 * 返回前的权限二次校验：即便 SQL 已下推，也按 FilterSpec 再筛一遍，双保险。
 */
public class PermissionPreFilter {

    public List<RetrievedChunk> apply(List<CandidateChunk> candidates, FilterSpec spec) {
        return candidates.stream()
                .filter(chunk -> spec.tenantId().equals(chunk.tenantId()))
                .filter(chunk -> spec.kbIds().isEmpty() || spec.kbIds().contains(chunk.kbId()))
                .filter(chunk -> spec.docTypes().isEmpty() || spec.docTypes().contains(chunk.docType()))
                .sorted(Comparator.comparingDouble(CandidateChunk::score).reversed())
                .limit(spec.topK())
                .map(chunk -> new RetrievedChunk(chunk.chunkId(), chunk.docId(), chunk.content(),
                        chunk.score(), chunk.docId()))
                .toList();
    }
}
