package com.ai.kb.agent.domain;

import java.util.Objects;

/** 待人工确认的工具调用，随 checkpoint 落盘，供批准/拒绝时续跑。 */
public record PendingApproval(String threadId, String toolName, String argsJson) {

    public PendingApproval {
        requireNotBlank(threadId, "threadId");
        requireNotBlank(toolName, "toolName");
        requireNotBlank(argsJson, "argsJson");
    }

    private static void requireNotBlank(String value, String field) {
        Objects.requireNonNull(value, field + " 不能为空");
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " 不能为空白");
        }
    }
}
