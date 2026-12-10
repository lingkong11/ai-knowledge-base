package com.ai.kb.conversation.domain;

/**
 * 来源卡片值对象，逐字段映射检索命中 RetrievedChunk，供回答引用与前端展示。
 */
public record SourceRef(String chunkId, String docId, String content, double score, String source) {
}
