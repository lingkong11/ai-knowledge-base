package com.ai.kb.modelgateway.domain;

/**
 * 模型调用入参：system 与 user 分离，用户内容永远只出现在 user 段。
 */
public record LlmRequest(String system, String user) {
}
