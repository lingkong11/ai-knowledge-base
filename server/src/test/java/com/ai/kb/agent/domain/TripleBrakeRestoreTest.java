package com.ai.kb.agent.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TripleBrakeRestoreTest {

    @Test
    void snapshotRestoresBudgetAndSeenCalls() {
        TripleBrake source = new TripleBrake(new AgentBudget(5, 100, 2));
        source.allow("kb_search", "{\"a\":1}");
        source.allow("kb_search", "{\"a\":1}");
        source.recordTokens(30);
        AgentRunState state = source.snapshot("tool");

        TripleBrake restored = new TripleBrake(new AgentBudget(5, 100, 2));
        restored.restore(state);

        assertEquals(30L, restored.usedTokens());
        assertTrue(restored.allow("other", "{}"));
        assertFalse(restored.allow("kb_search", "{\"a\":1}"));
    }

    @Test
    void restoredStateKeepsDuplicateCircuit() {
        TripleBrake source = new TripleBrake(new AgentBudget(10, 1000, 2));
        source.allow("t", "{\"a\":1}");
        source.allow("t", "{\"a\":1}");
        AgentRunState state = source.snapshot("agent");

        TripleBrake restored = new TripleBrake(new AgentBudget(10, 1000, 2));
        restored.restore(state);

        assertFalse(restored.allow("t", "{\"a\":1}"));
        assertEquals(BrakeReason.DUPLICATE_CALL, restored.lastReason());
    }

    @Test
    void restoreRejectsNull() {
        TripleBrake brake = new TripleBrake(new AgentBudget(5, 100, 2));
        try {
            brake.restore(null);
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertEquals("state 不能为空", expected.getMessage());
        }
    }

    @Test
    void snapshotStepsAreDefensiveCopies() {
        TripleBrake brake = new TripleBrake(new AgentBudget(5, 100, 2));
        AgentRunState state = brake.snapshot("agent");

        assertEquals(List.of(), state.steps());
    }
}
