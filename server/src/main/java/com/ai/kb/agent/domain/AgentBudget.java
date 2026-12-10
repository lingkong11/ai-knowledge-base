package com.ai.kb.agent.domain;

public record AgentBudget(int maxSteps, int maxTokens, int maxDuplicateCalls) {

    public AgentBudget {
        if (maxSteps <= 0 || maxTokens <= 0 || maxDuplicateCalls <= 0) {
            throw new IllegalArgumentException("Agent 预算三项都必须大于 0");
        }
    }
}
