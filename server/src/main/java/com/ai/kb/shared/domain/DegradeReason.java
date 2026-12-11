package com.ai.kb.shared.domain;

/**
 * 降级与拒绝原因码。对外可见，不静默吞错。
 */
public enum DegradeReason {
    NONE,
    CONTEXT_TRUNCATED,
    TOKEN_BUDGET,
    RATE_LIMITED,
    CIRCUIT_OPEN
}
