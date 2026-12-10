package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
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

    public ToolCallUseCase(ToolRegistry registry) {
        this(registry, Validation.buildDefaultValidatorFactory().getValidator());
    }

    public ToolCallUseCase(ToolRegistry registry, Validator validator) {
        this.registry = registry;
        this.validator = validator;
    }

    public ToolCallResult call(String toolName, Object args) {
        ToolPort tool = registry.get(toolName);
        if (tool == null) {
            return ToolCallResult.rejected("未注册的工具: " + toolName);
        }
        Set<ConstraintViolation<Object>> violations = validator.validate(args);
        if (!violations.isEmpty()) {
            String detail = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining("; "));
            return ToolCallResult.rejected("参数校验失败: " + detail);
        }
        return tool.execute(args);
    }
}
