package com.ai.kb.retrieval.domain;

/**
 * 面向 SSE sources 卡片的检索命中；score 为余弦相似度，越大越近。
 */
public record RetrievedChunk(String chunkId, String docId, String content, double score, String source) {
}
