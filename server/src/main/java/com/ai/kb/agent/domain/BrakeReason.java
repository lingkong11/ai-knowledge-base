package com.ai.kb.agent.domain;

/**
 * 刹车原因码。供日志与结果对象回显，避免静默停止。
 */
public enum BrakeReason {
    NONE,
    MAX_STEPS,
    TOKEN_BUDGET,
    DUPLICATE_CALL
}
