package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentBudget;
import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.ApprovalDecision;
import com.ai.kb.agent.domain.ApprovalPolicy;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentSessionPauseTest {

    static class RecordingTool implements ToolPort {
        private final String toolName;
        final List<String> executions = new ArrayList<>();

        RecordingTool(String toolName) {
            this.toolName = toolName;
        }

        @Override public String name() { return toolName; }
        @Override public String description() { return "test"; }
        @Override public Class<?> argumentType() { return Object.class; }
        @Override public ToolCallResult execute(Object args) {
            executions.add(toolName);
            return new ToolCallResult(true, "executed:" + toolName, "");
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
    private final RecordingTool writeTool = new RecordingTool("leave_apply");
    private final RecordingTool readTool = new RecordingTool("kb_search");

    private final ApprovalPolicy policy = toolName ->
            "leave_apply".equals(toolName) ? ApprovalDecision.REVIEW : ApprovalDecision.ALLOW;

    private AgentSessionUseCase session() {
        ToolCallUseCase toolCalls = new ToolCallUseCase(new ToolRegistry(List.of(writeTool, readTool)));
        TripleBrake brake = new TripleBrake(new AgentBudget(8, 12000, 3));
        ReActUseCase reAct = new ReActUseCase(toolCalls, brake, (toolName, json) -> new Object());
        return new AgentSessionUseCase(checkpoints, reAct, policy);
    }

    @Test
    void writeToolPausesWithoutExecuting() {
        ReActCallResult result = session().call("t1", "leave_apply", "{\"days\":2}");

        assertEquals(false, result.ok());
        assertEquals(BrakeReason.PAUSED, result.reason());
        assertTrue(writeTool.executions.isEmpty());
    }

    @Test
    void pauseMarksNextNodeAndPersistsPending() {
        session().call("t1", "leave_apply", "{\"days\":2}");

        AgentCheckpoint saved = checkpoints.saved;
        assertEquals("approval:pending", saved.state().nextNode());
        Optional<PendingApproval> pending = saved.state().pending();
        assertTrue(pending.isPresent());
        assertEquals("leave_apply", pending.get().toolName());
        assertEquals("{\"days\":2}", pending.get().argsJson());
    }

    @Test
    void readToolStillExecutes() {
        ReActCallResult result = session().call("t2", "kb_search", "{\"query\":\"x\"}");

        assertEquals(true, result.ok());
        assertEquals(BrakeReason.NONE, result.reason());
        assertEquals(1, readTool.executions.size());
    }
}
