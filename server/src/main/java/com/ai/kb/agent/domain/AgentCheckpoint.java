package com.ai.kb.agent.domain;

import java.util.List;
import java.util.Map;

public record AgentCheckpoint(String threadId, String checkpointId, AgentRunState state) {

    public static AgentCheckpoint empty(String threadId) {
        return new AgentCheckpoint(threadId, "", new AgentRunState(
                List.of(), 0L, Map.of(), "agent"));
    }
}
