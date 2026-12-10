package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallNode;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * 工具执行编排：校验前置于执行，非法参数不产生副作用。
 */
public class ToolCallUseCase {

    private final ToolRegistry registry;
    private final Validator validator;
    private final CallLogger callLogger;

    public ToolCallUseCase(ToolRegistry registry) {
        this(registry, Validation.buildDefaultValidatorFactory().getValidator(), null);
    }

    public ToolCallUseCase(ToolRegistry registry, Validator validator) {
        this(registry, validator, null);
    }

    public ToolCallUseCase(ToolRegistry registry, CallLogger callLogger) {
        this(registry, Validation.buildDefaultValidatorFactory().getValidator(), callLogger);
    }

    public ToolCallUseCase(ToolRegistry registry, Validator validator, CallLogger callLogger) {
        this.registry = registry;
        this.validator = validator;
        this.callLogger = callLogger;
    }

    public ToolCallResult call(String toolName, Object args) {
        long start = System.nanoTime();
        ToolCallResult result = null;
        try {
            ToolPort tool = registry.get(toolName);
            if (tool == null) {
                result = ToolCallResult.rejected("未注册的工具: " + toolName);
            } else if (validator != null) {
                Set<ConstraintViolation<Object>> violations = validator.validate(args);
                if (!violations.isEmpty()) {
                    String detail = violations.stream()
                            .map(v -> v.getPropertyPath() + " " + v.getMessage())
                            .collect(Collectors.joining("; "));
                    result = ToolCallResult.rejected("参数校验失败: " + detail);
                } else {
                    result = tool.execute(args);
                }
            } else {
                result = tool.execute(args);
            }
            return result;
        } finally {
            if (callLogger != null) {
                callLogger.record(CallNode.TOOL, "INTERNAL", "tool:" + toolName,
                        (System.nanoTime() - start) / 1_000_000, result != null && result.ok(), null);
            }
        }
    }
}
