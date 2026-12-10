package com.ai.kb.agent.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 三重刹车：步数 / token / 同参重复调用。每一步先过预算再过去重，
 * 任一命中即拒绝并回显原因码。快照与回填用于 threadId 恢复。
 */
public class TripleBrake {

    private final BudgetGuard budgetGuard;
    private final int maxDuplicateCalls;
    private final Map<ToolCallKey, Integer> seen = new HashMap<>();
    private final List<AgentStepRecord> steps = new ArrayList<>();
    private BrakeReason lastReason = BrakeReason.NONE;

    public TripleBrake(AgentBudget budget) {
        this.budgetGuard = new BudgetGuard(budget);
        this.maxDuplicateCalls = budget.maxDuplicateCalls();
    }

    public boolean allow(String toolName, String argsJson) {
        if (!budgetGuard.tryStep()) {
            lastReason = budgetGuard.lastReason();
            return false;
        }
        ToolCallKey key = ToolCallKey.of(toolName, argsJson);
        int count = seen.merge(key, 1, Integer::sum);
        if (count > maxDuplicateCalls) {
            lastReason = BrakeReason.DUPLICATE_CALL;
            return false;
        }
        lastReason = BrakeReason.NONE;
        return true;
    }

    public void recordTokens(long tokens) {
        budgetGuard.recordTokens(tokens);
    }

    public BrakeReason lastReason() {
        return lastReason;
    }

    public long usedTokens() {
        return budgetGuard.totalTokens();
    }

    public int stepCount() {
        return steps.size();
    }

    public AgentRunState snapshot(String nextNode) {
        return new AgentRunState(
                List.copyOf(steps),
                budgetGuard.totalTokens(),
                Map.copyOf(seen),
                nextNode == null ? "agent" : nextNode);
    }

    public void restore(AgentRunState state) {
        if (state == null) {
            throw new IllegalArgumentException("state 不能为空");
        }
        budgetGuard.restore(state.steps().size(), state.usedTokens());
        seen.clear();
        seen.putAll(state.seenCalls());
        steps.clear();
        steps.addAll(state.steps());
        lastReason = BrakeReason.NONE;
    }

    public void recordStep(AgentStepRecord step) {
        if (step == null) {
            throw new IllegalArgumentException("step 不能为空");
        }
        steps.add(step);
    }
}
