package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.modelgateway.domain.StoredPromptSpec;

import java.util.List;

public final class PromptSpecDtos {

    private PromptSpecDtos() {
    }

    public record SpecDto(String code, String role, String task, String contextLabel,
                          String format, String description) {
        static SpecDto of(StoredPromptSpec stored) {
            return new SpecDto(stored.code(), stored.role(), stored.task(), stored.contextLabel(),
                    stored.format(), stored.description());
        }
    }

    public record ListResponse(List<SpecDto> specs) {
    }

    public record SelectRequest(String code) {
    }

    public record SelectResponse(String code) {
    }
}
