package com.ai.kb.modelgateway.domain;

/**
 * 回答随包携带 provider，便于验证切换确实生效；provider 不作为业务标识。
 */
public record LlmResponse(String text, String provider, TokenUsage usage) {
}
