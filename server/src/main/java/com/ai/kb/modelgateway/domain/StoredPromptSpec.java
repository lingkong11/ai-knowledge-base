package com.ai.kb.modelgateway.domain;

public record StoredPromptSpec(String code, String role, String task,
                               String contextLabel, String format, String description) {
}
