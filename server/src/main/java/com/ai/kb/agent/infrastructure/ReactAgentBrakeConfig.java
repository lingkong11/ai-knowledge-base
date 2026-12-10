package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.AgentBudget;

/**
 * 把领域预算翻译成 ReactAgent 框架参数。框架用 toolCallLimits(maxPerTool, maxTotal)
 * 设调用上限，token 预算由领域 TripleBrake 在每次调用后累计检查。
 */
public record ReactAgentBrakeConfig(int maxTotalToolCalls, int maxCallsPerTool, int tokenBudget) {

    public static ReactAgentBrakeConfig from(AgentBudget budget) {
        if (budget == null) {
            throw new IllegalArgumentException("AgentBudget 不能为空");
        }
        return new ReactAgentBrakeConfig(
                budget.maxSteps(),
                budget.maxDuplicateCalls(),
                budget.maxTokens());
    }
}
