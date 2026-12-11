package com.ai.kb.modelgateway.domain;

/**
 * 流式增量片段。done 为 true 时 text 为空，usage 可随结束帧携带。
 */
public record LlmChunk(String text, boolean done, TokenUsage usage) {

    public LlmChunk(String text, boolean done) {
        this(text, done, null);
    }

    public static LlmChunk end() {
        return new LlmChunk("", true, null);
    }

    public static LlmChunk end(TokenUsage usage) {
        return new LlmChunk("", true, usage);
    }
}
