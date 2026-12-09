package com.ai.kb.modelgateway.domain;

public record LlmResponse(String text, String provider, TokenUsage usage) {
}
