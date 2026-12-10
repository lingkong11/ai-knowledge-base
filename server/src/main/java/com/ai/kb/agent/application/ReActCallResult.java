package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.BrakeReason;

public record ReActCallResult(boolean ok, String content, BrakeReason reason) {

    public static ReActCallResult stopped(BrakeReason reason) {
        return new ReActCallResult(false, "Agent 已停止: " + reason, reason);
    }
}
