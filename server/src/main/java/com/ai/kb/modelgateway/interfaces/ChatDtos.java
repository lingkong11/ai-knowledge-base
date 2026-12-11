package com.ai.kb.modelgateway.interfaces;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 校验注解只放在接口层，避免 Bean Validation 侵入 domain。
 */
public final class ChatDtos {

    private ChatDtos() {
    }

    public record ChatRequest(@NotBlank @Size(max = 4000) String question) {
    }

    public record UsageDto(int promptTokens, int completionTokens, int totalTokens) {
    }

    public record ChatReply(String answer, String provider, UsageDto usage) {
    }

    public record ErrorDto(String error) {
    }

    public record ChunkDto(String text, boolean done) {
    }

    public record DoneDto(String provider, int totalTokens, boolean degraded, String reason) {
        public DoneDto(String provider, int totalTokens) {
            this(provider, totalTokens, false, null);
        }
    }
}
