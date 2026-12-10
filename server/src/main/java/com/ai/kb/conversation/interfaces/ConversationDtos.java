package com.ai.kb.conversation.interfaces;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * conversation 端点请求 DTO；校验注解只放接口层，domain 不侵入 Bean Validation。
 * topK 用包装类型以容忍 JSON 省略，构造器补默认值 5。
 */
public final class ConversationDtos {

    private ConversationDtos() {
    }

    public record QueryRequest(
            @NotBlank String tenantId,
            @NotBlank @Size(max = 4000) String question,
            @Min(1) Integer topK,
            List<String> kbIds,
            List<String> docTypes) {
        public QueryRequest {
            if (topK == null || topK <= 0) {
                topK = 5;
            }
        }
    }

    public record OneShotRequest(
            @NotBlank String tenantId,
            @NotBlank @Size(max = 4000) String question,
            @NotBlank String threadId,
            @Min(1) Integer topK) {
        public OneShotRequest {
            if (topK == null || topK <= 0) {
                topK = 5;
            }
        }
    }
}
