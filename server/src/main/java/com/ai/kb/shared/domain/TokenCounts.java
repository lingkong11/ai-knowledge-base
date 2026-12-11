package com.ai.kb.shared.domain;

/**
 * 跨层传递的 token 计数，避免 shared 反向依赖 modelgateway。
 */
public record TokenCounts(int promptTokens, int completionTokens, int totalTokens) {

    public static TokenCounts of(int prompt, int completion) {
        return new TokenCounts(prompt, completion, prompt + completion);
    }

    public static TokenCounts empty() {
        return new TokenCounts(0, 0, 0);
    }
}
