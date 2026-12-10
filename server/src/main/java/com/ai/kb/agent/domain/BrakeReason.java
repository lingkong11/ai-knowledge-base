package com.ai.kb.agent.domain;

/**
 * 停止原因码。供日志与结果对象回显，避免静默停止。
 * 既有刹车（MAX_STEPS/TOKEN_BUDGET/DUPLICATE_CALL）与 HITL 暂停（PAUSED/REJECTED）共用此字段。
 */
public enum BrakeReason {
    NONE,
    MAX_STEPS,
    TOKEN_BUDGET,
    DUPLICATE_CALL,
    PAUSED,
    REJECTED
}
