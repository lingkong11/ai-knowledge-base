package com.ai.kb.agent.domain;

/**
 * 工具端口。argumentType 上的 Bean Validation 注解是校验的唯一来源，
 * 让校验规则与工具参数定义在一起，不散落在执行分支里。
 */
public interface ToolPort {

    String name();

    String description();

    Class<?> argumentType();

    ToolCallResult execute(Object args);
}
