package com.ai.kb.agent.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.function.BiFunction;

/**
 * 把模型给出的工具参数 JSON 转成工具声明的 argumentType 实例，
 * 让 Bean Validation 能按工具自己的注解校验。
 */
public class ToolArgumentParser implements BiFunction<String, String, Object> {

    private final Map<String, Class<?>> types;
    private final ObjectMapper mapper = new ObjectMapper();

    public ToolArgumentParser(Map<String, Class<?>> types) {
        this.types = Map.copyOf(types);
    }

    @Override
    public Object apply(String toolName, String argsJson) {
        Class<?> type = types.get(toolName);
        if (type == null) {
            throw new IllegalArgumentException("工具参数类型未注册: " + toolName);
        }
        try {
            return mapper.readValue(argsJson, type);
        } catch (Exception e) {
            throw new IllegalArgumentException("工具参数解析失败: " + toolName, e);
        }
    }
}
