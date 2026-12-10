package com.ai.kb.knowledge.domain;

/**
 * 分块产物：入库前的纯数据载体，不依赖任何框架。
 */
public record DocumentChunkDraft(int index, String content, String title, float[] embedding) {

    public DocumentChunkDraft(int index, String content, String title) {
        this(index, content, title, null);
    }

    public DocumentChunkDraft withEmbedding(float[] vector) {
        return new DocumentChunkDraft(index, content, title, vector);
    }
}
