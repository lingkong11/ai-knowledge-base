package com.ai.kb.modelgateway.domain;

/**
 *  token 计量值对象，字段与 ChatResponse 的 Usage 对齐。
 */
public record TokenUsage(int promptTokens, int completionTokens, int totalTokens) {

    public static TokenUsage of(int prompt, int completion) {
        return new TokenUsage(prompt, completion, prompt + completion);
    }
}
