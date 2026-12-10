package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.shared.domain.BusinessConstants;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 写工具：提交请假申请。天数用注解限 1–30，防止模型构造越界参数。
 */
public class LeaveApplyTool implements ToolPort {

    private final AtomicLong sequence = new AtomicLong();

    public record LeaveApplyArgs(@Min(1) @Max(30) int days, @NotBlank String reason) {
    }

    @Override
    public String name() {
        return BusinessConstants.TOOL_LEAVE_APPLY;
    }

    @Override
    public String description() {
        return "提交一条请假申请";
    }

    @Override
    public Class<?> argumentType() {
        return LeaveApplyArgs.class;
    }

    @Override
    public ToolCallResult execute(Object args) {
        LeaveApplyArgs typed = (LeaveApplyArgs) args;
        long id = sequence.incrementAndGet();
        return new ToolCallResult(true,
                "申请 LEAVE-" + id + " 已提交: " + typed.days() + "天 " + typed.reason(), "");
    }
}
