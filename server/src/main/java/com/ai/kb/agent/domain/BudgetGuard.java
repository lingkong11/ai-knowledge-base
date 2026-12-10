package com.ai.kb.agent.domain;

/**
 * 步数与 token 两道刹车。每次 tryStep 都检查两道；原因码回显命中的那道。
 */
public class BudgetGuard {

    private final AgentBudget budget;
    private int steps;
    private long totalTokens;
    private BrakeReason lastReason = BrakeReason.NONE;

    public BudgetGuard(AgentBudget budget) {
        this.budget = budget;
    }

    public boolean tryStep() {
        if (steps >= budget.maxSteps()) {
            lastReason = BrakeReason.MAX_STEPS;
            return false;
        }
        if (totalTokens >= budget.maxTokens()) {
            lastReason = BrakeReason.TOKEN_BUDGET;
            return false;
        }
        steps++;
        lastReason = BrakeReason.NONE;
        return true;
    }

    public void recordTokens(long tokens) {
        if (tokens > 0) {
            totalTokens += tokens;
        }
    }

    public long totalTokens() {
        return totalTokens;
    }

    public BrakeReason lastReason() {
        return lastReason;
    }
}
