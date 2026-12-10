package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolValidationTest {

    public record LeaveArgs(@Min(1) @Max(30) int days, @NotBlank String reason) {
    }

    static class CountingTool implements ToolPort {
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public String name() {
            return "leave_apply";
        }

        @Override
        public String description() {
            return "提交请假申请";
        }

        @Override
        public Class<?> argumentType() {
            return LeaveArgs.class;
        }

        @Override
        public ToolCallResult execute(Object args) {
            calls.incrementAndGet();
            return new ToolCallResult(true, "已提交", "");
        }
    }

    @Test
    void invalidArgsNeverReachExecute() {
        CountingTool tool = new CountingTool();
        ToolCallUseCase useCase = new ToolCallUseCase(new ToolRegistry(List.of(tool)));

        ToolCallResult result = useCase.call("leave_apply", new LeaveArgs(0, ""));

        assertFalse(result.ok());
        assertTrue(result.error().contains("days") || result.error().contains("reason"));
        assertEquals(0, tool.calls.get(), "校验失败时 execute 绝不能被调用");
    }

    @Test
    void validArgsExecuteOnce() {
        CountingTool tool = new CountingTool();
        ToolCallUseCase useCase = new ToolCallUseCase(new ToolRegistry(List.of(tool)));

        ToolCallResult result = useCase.call("leave_apply", new LeaveArgs(3, "年假"));

        assertTrue(result.ok());
        assertEquals("已提交", result.content());
        assertEquals(1, tool.calls.get());
    }

    @Test
    void unregisteredToolIsRejected() {
        CountingTool tool = new CountingTool();
        ToolCallUseCase useCase = new ToolCallUseCase(new ToolRegistry(List.of(tool)));

        ToolCallResult result = useCase.call("unknown_tool", new LeaveArgs(3, "年假"));

        assertFalse(result.ok());
        assertTrue(result.error().contains("unknown_tool"));
        assertEquals(0, tool.calls.get());
    }
}
