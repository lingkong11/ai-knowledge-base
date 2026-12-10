package com.ai.kb.agent.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TripleBrakeTest {

    @Test
    void duplicateCallsAreCutOffAtThreshold() {
        TripleBrake brake = new TripleBrake(new AgentBudget(10, 1000, 2));
        String args = "{\"days\":3}";

        assertTrue(brake.allow("leave_apply", args));
        assertTrue(brake.allow("leave_apply", args));
        assertFalse(brake.allow("leave_apply", args));
        assertEquals(BrakeReason.DUPLICATE_CALL, brake.lastReason());
    }

    @Test
    void differentArgsDoNotTripDuplicateBrake() {
        TripleBrake brake = new TripleBrake(new AgentBudget(10, 1000, 1));

        assertTrue(brake.allow("leave_apply", "{\"days\":3}"));
        assertTrue(brake.allow("leave_apply", "{\"days\":4}"));
    }

    @Test
    void allThreeBrakesCoexist() {
        TripleBrake brake = new TripleBrake(new AgentBudget(2, 50, 1));
        String args = "{\"days\":3}";

        assertTrue(brake.allow("leave_apply", args));
        assertFalse(brake.allow("leave_apply", args));   // duplicate
        brake.recordTokens(60);
        assertFalse(brake.allow("kb_search", "{\"query\":\"x\"}")); // token budget
    }

    @Test
    void stepLimitAlsoApplies() {
        TripleBrake brake = new TripleBrake(new AgentBudget(1, 1000, 5));

        assertTrue(brake.allow("a", "{}"));
        assertFalse(brake.allow("b", "{}"));
        assertEquals(BrakeReason.MAX_STEPS, brake.lastReason());
    }
}
