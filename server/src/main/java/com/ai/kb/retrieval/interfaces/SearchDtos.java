package com.ai.kb.retrieval.interfaces;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.util.List;

/**
 * 检索请求与响应 DTO，不直接暴露 domain 类型。
 */
public final class SearchDtos {

    private SearchDtos() {
    }

    public record SearchRequest(@NotBlank String tenantId, List<String> kbIds, List<String> docTypes,
                                @Positive int topK, @NotBlank String queryVector) {
    }

    public record HitDto(String chunkId, String docId, String content, double score, String source) {
    }

    public record SearchResponse(List<HitDto> hits) {
    }
}
