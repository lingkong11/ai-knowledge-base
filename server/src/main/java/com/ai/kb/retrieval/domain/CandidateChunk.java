package com.ai.kb.retrieval.domain;

/**
 * 检索候选：携带权限维度，供预过滤器在返回前剔除越权片。
 */
public record CandidateChunk(String chunkId, String docId, String tenantId, String kbId,
                             String docType, String content, double score) {
}
