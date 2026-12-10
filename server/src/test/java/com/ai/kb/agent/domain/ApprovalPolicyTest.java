package com.ai.kb.agent.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApprovalPolicyTest {

    private final ApprovalPolicy policy = new WriteToolApprovalPolicy(java.util.Set.of("leave_apply"));

    @Test
    void writeToolRequiresReview() {
        assertEquals(ApprovalDecision.REVIEW, policy.decide("leave_apply"));
    }

    @Test
    void readToolIsAllowed() {
        assertEquals(ApprovalDecision.ALLOW, policy.decide("kb_search"));
    }

    @Test
    void unknownToolDefaultsToAllow() {
        assertEquals(ApprovalDecision.ALLOW, policy.decide("future_read_tool"));
    }

    @Test
    void pendingApprovalRejectsBlankFields() {
        assertThrows(IllegalArgumentException.class, () -> new PendingApproval("t1", "leave_apply", ""));
    }
}
