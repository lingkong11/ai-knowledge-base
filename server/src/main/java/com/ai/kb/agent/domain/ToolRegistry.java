package com.ai.kb.agent.domain;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 工具白名单。模型只能调用注册的 name，未注册的直接拒绝。
 */
public class ToolRegistry {

    private final Map<String, ToolPort> tools;

    public ToolRegistry(List<ToolPort> tools) {
        this.tools = tools.stream()
                .collect(Collectors.toMap(ToolPort::name, Function.identity()));
    }

    public ToolPort get(String name) {
        return tools.get(name);
    }

    public List<String> registeredNames() {
        return List.copyOf(tools.keySet());
    }
}
