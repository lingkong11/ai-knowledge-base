package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentBudget;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.agent.domain.TripleBrake;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReActUseCaseTest {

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

    @Test
    void repeatedToolCallIsStoppedAndReasonVisible() {
        CountingTool tool = new CountingTool();
        ReActUseCase useCase = new ReActUseCase(
                new ToolCallUseCase(new ToolRegistry(List.of(tool))),
                new TripleBrake(new AgentBudget(10, 1000, 2)),
                (name, json) -> new Object());

        assertTrue(useCase.call("t", "{\"a\":1}").ok());
        assertTrue(useCase.call("t", "{\"a\":1}").ok());
        var stopped = useCase.call("t", "{\"a\":1}");

        assertFalse(stopped.ok());
        assertEquals(BrakeReason.DUPLICATE_CALL, stopped.reason());
        assertEquals(2, tool.calls.get());
    }

    @Test
    void tokenBudgetStopsFurtherCalls() {
        CountingTool tool = new CountingTool();
        ReActUseCase useCase = new ReActUseCase(
                new ToolCallUseCase(new ToolRegistry(List.of(tool))),
                new TripleBrake(new AgentBudget(10, 5, 5)),
                (name, json) -> new Object());

        useCase.recordTokens(6);
        var stopped = useCase.call("t", "{\"a\":1}");

        assertFalse(stopped.ok());
        assertEquals(BrakeReason.TOKEN_BUDGET, stopped.reason());
        assertEquals(0, tool.calls.get());
    }
}
