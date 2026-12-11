package com.ai.kb.modelgateway.application;

import com.ai.kb.shared.domain.DegradeReason;

/**
 * 调用入口被限流或熔断拒绝。原因码对外可见，HTTP 层映射 429/503。
 */
public class LlmRejectedException extends RuntimeException {

    private final DegradeReason reason;

    public LlmRejectedException(DegradeReason reason, String message) {
        this(reason, message, null);
    }

    public LlmRejectedException(DegradeReason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public DegradeReason reason() {
        return reason;
    }
}
