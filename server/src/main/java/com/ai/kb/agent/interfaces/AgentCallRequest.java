package com.ai.kb.agent.interfaces;

public record AgentCallRequest(String threadId, String tool, String argsJson) {
}
