package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentBudget;
import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.PendingApproval;
import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.agent.domain.TripleBrake;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApprovalUseCaseTest {

    static class RecordingTool implements ToolPort {
        final List<String> executions = new ArrayList<>();
        @Override public String name() { return "leave_apply"; }
        @Override public String description() { return "test"; }
        @Override public Class<?> argumentType() { return Object.class; }
        @Override public ToolCallResult execute(Object args) {
            executions.add("leave_apply");
            return new ToolCallResult(true, "申请已提交", "");
        }
    }

    static class FakeCheckpoints implements CheckpointPort {
        AgentCheckpoint saved;
        @Override public void save(AgentCheckpoint checkpoint) { saved = checkpoint; }
        @Override public Optional<AgentCheckpoint> load(String threadId) {
            return Optional.ofNullable(saved).filter(c -> c.threadId().equals(threadId));
        }
        @Override public List<AgentCheckpoint> history(String threadId) {
            return saved == null ? List.of() : List.of(saved);
        }
    }

    private final FakeCheckpoints checkpoints = new FakeCheckpoints();
    private final RecordingTool writeTool = new RecordingTool();

    private ReActUseCase reAct() {
        ToolCallUseCase toolCalls = new ToolCallUseCase(new ToolRegistry(List.of(writeTool)));
        return new ReActUseCase(toolCalls, new TripleBrake(new AgentBudget(8, 12000, 3)),
                (toolName, json) -> new Object());
    }

    private ApprovalUseCase approval() {
        return new ApprovalUseCase(checkpoints, reAct());
    }

    private void seedPending(String threadId) {
        TripleBrake brake = new TripleBrake(new AgentBudget(8, 12000, 3));
        var state = brake.snapshot("approval:pending");
        var withPending = new com.ai.kb.agent.domain.AgentRunState(
                state.steps(), state.usedTokens(), state.seenCalls(), state.nextNode(),
                new PendingApproval(threadId, "leave_apply", "{\"days\":2}"));
        checkpoints.save(new AgentCheckpoint(threadId, UUID.randomUUID().toString(), withPending));
    }

    @Test
    void approveExecutesWriteToolAndClearsPending() {
        seedPending("t1");
        ReActCallResult result = approval().approve("t1");

        assertTrue(result.ok());
        assertEquals(BrakeReason.NONE, result.reason());
        assertEquals(1, writeTool.executions.size());
        assertTrue(checkpoints.saved.state().pending().isEmpty());
        assertEquals("agent", checkpoints.saved.state().nextNode());
    }

    @Test
    void rejectDoesNotExecuteToolAndClearsPending() {
        seedPending("t2");
        ReActCallResult result = approval().reject("t2");

        assertFalse(result.ok());
        assertEquals(BrakeReason.REJECTED, result.reason());
        assertTrue(writeTool.executions.isEmpty());
        assertTrue(checkpoints.saved.state().pending().isEmpty());
        assertEquals("agent", checkpoints.saved.state().nextNode());
    }

    @Test
    void pendingReturnsApprovalWhenSeeded() {
        seedPending("t3");
        Optional<PendingApproval> pending = approval().pending("t3");

        assertTrue(pending.isPresent());
        assertEquals("leave_apply", pending.get().toolName());
    }

    @Test
    void approveWithoutPendingThrows() {
        seedPending("t4");
        approval().approve("t4");
        assertThrows(IllegalArgumentException.class, () -> approval().approve("t4"));
    }

    @Test
    void unknownThreadThrows() {
        assertThrows(IllegalArgumentException.class, () -> approval().approve("missing"));
    }
}
