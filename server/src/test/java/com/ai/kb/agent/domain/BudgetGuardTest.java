package com.ai.kb.agent.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BudgetGuardTest {

    @Test
    void stopsWhenStepLimitReached() {
        BudgetGuard guard = new BudgetGuard(new AgentBudget(2, 1000, 3));

        assertTrue(guard.tryStep());
        assertTrue(guard.tryStep());
        assertFalse(guard.tryStep());
        assertEquals(BrakeReason.MAX_STEPS, guard.lastReason());
    }

    @Test
    void stopsWhenTokenBudgetExceeded() {
        BudgetGuard guard = new BudgetGuard(new AgentBudget(10, 100, 3));

        guard.recordTokens(60);
        assertTrue(guard.tryStep());
        guard.recordTokens(50);
        assertFalse(guard.tryStep());
        assertEquals(BrakeReason.TOKEN_BUDGET, guard.lastReason());
        assertTrue(guard.totalTokens() >= 110);
    }

    @Test
    void rejectsInvalidBudget() {
        assertThrows(IllegalArgumentException.class,
                () -> new AgentBudget(0, 100, 3));
    }
}
