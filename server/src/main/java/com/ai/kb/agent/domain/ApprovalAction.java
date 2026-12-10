package com.ai.kb.agent.domain;

/**
 * 人工审批动作。value 与 HTTP 请求体既有值一致。
 */
public enum ApprovalAction {
    APPROVE("approve"),
    REJECT("reject");

    private final String value;

    ApprovalAction(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static ApprovalAction fromValue(String value) {
        for (ApprovalAction action : values()) {
            if (action.value.equalsIgnoreCase(value)) {
                return action;
            }
        }
        throw new IllegalArgumentException("未知审批动作: " + value);
    }
}
