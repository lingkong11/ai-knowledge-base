package com.ai.kb.agent.domain;

public record ToolCallResult(boolean ok, String content, String error) {

    public static ToolCallResult rejected(String reason) {
        return new ToolCallResult(false, "", reason);
    }
}
