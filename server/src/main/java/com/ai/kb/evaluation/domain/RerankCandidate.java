package com.ai.kb.evaluation.domain;

public record RerankCandidate(String docId, String text) {

    public RerankCandidate {
        if (docId == null || docId.isBlank()) {
            throw new IllegalArgumentException("Rerank 候选 docId 不能为空");
        }
        text = text == null ? docId : text;
    }
}
