package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentBudget;
import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.agent.domain.TripleBrake;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentSessionUseCaseTest {

    static class CountingTool implements ToolPort {
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public String name() {
            return "t";
        }

        @Override
        public String description() {
            return "test";
        }

        @Override
        public Class<?> argumentType() {
            return Object.class;
        }

        @Override
        public ToolCallResult execute(Object args) {
            calls.incrementAndGet();
            return new ToolCallResult(true, "ok", "");
        }
    }

    static class MemoryCheckpoints implements CheckpointPort {
        final Map<String, AgentCheckpoint> store = new HashMap<>();
        final List<AgentCheckpoint> saved = new ArrayList<>();

        @Override
        public void save(AgentCheckpoint checkpoint) {
            store.put(checkpoint.threadId(), checkpoint);
            saved.add(checkpoint);
        }

        @Override
        public Optional<AgentCheckpoint> load(String threadId) {
            return Optional.ofNullable(store.get(threadId));
        }

        @Override
        public List<AgentCheckpoint> history(String threadId) {
            return saved.stream().filter(cp -> cp.threadId().equals(threadId)).toList();
        }
    }

    private AgentSessionUseCase session(CountingTool tool, CheckpointPort port) {
        ReActUseCase reAct = new ReActUseCase(
                new ToolCallUseCase(new ToolRegistry(List.of(tool))),
                new TripleBrake(new AgentBudget(10, 1000, 2)),
                (name, json) -> new Object());
        return new AgentSessionUseCase(port, reAct);
    }

    @Test
    void repeatedCallAcrossRestartStillCircuits() {
        CountingTool tool = new CountingTool();
        MemoryCheckpoints port = new MemoryCheckpoints();
        AgentSessionUseCase first = session(tool, port);

        assertTrue(first.call("thread-1", "t", "{\"a\":1}").ok());
        assertTrue(session(tool, port).call("thread-1", "t", "{\"a\":1}").ok());
        ReActCallResult blocked = session(tool, port).call("thread-1", "t", "{\"a\":1}");

        assertFalse(blocked.ok());
        assertEquals(BrakeReason.DUPLICATE_CALL, blocked.reason());
        assertEquals(2, tool.calls.get());
        assertEquals(3, port.history("thread-1").size());
    }

    @Test
    void recoverLoadsSavedCheckpoint() {
        CountingTool tool = new CountingTool();
        MemoryCheckpoints port = new MemoryCheckpoints();
        session(tool, port).call("thread-2", "t", "{\"a\":1}");

        AgentCheckpoint recovered = session(tool, port).recover("thread-2").orElseThrow();

        assertEquals("thread-2", recovered.threadId());
        assertEquals(1, recovered.state().steps().size());
        assertEquals(1, recovered.state().seenCalls().size());
    }

    @Test
    void unknownThreadStartsWithEmptyState() {
        CountingTool tool = new CountingTool();
        MemoryCheckpoints port = new MemoryCheckpoints();
        AgentSessionUseCase useCase = session(tool, port);

        assertTrue(useCase.recover("fresh").isEmpty());
        assertTrue(useCase.call("fresh", "t", "{\"a\":1}").ok());
        assertEquals(1, port.load("fresh").orElseThrow().state().steps().size());
    }

    @Test
    void blankArgumentsAreRejected() {
        CountingTool tool = new CountingTool();
        AgentSessionUseCase useCase = session(tool, new MemoryCheckpoints());

        try {
            useCase.call("", "t", "{}");
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertEquals(0, tool.calls.get());
        }
        try {
            useCase.call("thread", "", "{}");
            throw new AssertionError("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertEquals(0, tool.calls.get());
        }
    }
}
