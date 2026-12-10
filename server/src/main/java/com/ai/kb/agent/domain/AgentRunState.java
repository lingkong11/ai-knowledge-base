package com.ai.kb.agent.domain;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public record AgentRunState(List<AgentStepRecord> steps, long usedTokens,
                            Map<ToolCallKey, Integer> seenCalls, String nextNode,
                            PendingApproval pendingApproval) {

    public AgentRunState {
        steps = List.copyOf(steps);
        seenCalls = Map.copyOf(seenCalls);
    }

    /** 兼容 KB-AI-005 的四参构造：无待审批项。 */
    public AgentRunState(List<AgentStepRecord> steps, long usedTokens,
                         Map<ToolCallKey, Integer> seenCalls, String nextNode) {
        this(steps, usedTokens, seenCalls, nextNode, null);
    }

    public Optional<PendingApproval> pending() {
        return Optional.ofNullable(pendingApproval);
    }
}
