package com.ai.kb.modelgateway.domain;

/**
 * 流式增量片段。done 为 true 时 text 为空，仅表示流结束。
 */
public record LlmChunk(String text, boolean done) {

    public static LlmChunk end() {
        return new LlmChunk("", true);
    }
}
