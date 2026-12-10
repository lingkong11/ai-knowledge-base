package com.ai.kb.agent.domain;

import java.util.List;
import java.util.Map;

public record AgentRunState(List<AgentStepRecord> steps, long usedTokens,
                            Map<ToolCallKey, Integer> seenCalls, String nextNode) {

    public AgentRunState {
        steps = List.copyOf(steps);
        seenCalls = Map.copyOf(seenCalls);
    }
}
