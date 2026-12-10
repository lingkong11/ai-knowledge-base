package com.ai.kb.agent.domain;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 重复调用识别键。argsHash 用扁平 JSON 的键排序规范化，
 * 让 {a,b} 与 {b,a} 视为同一调用，避免模型调参数顺序绕过去重。
 */
public record ToolCallKey(String toolName, String argsHash) {

    private static final Pattern FIELD = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(\"[^\"]*\"|-?\\d+(?:\\.\\d+)?|true|false|null)");

    public static ToolCallKey of(String toolName, String argsJson) {
        Matcher matcher = FIELD.matcher(argsJson == null ? "" : argsJson.replaceAll("\\s+", ""));
        java.util.List<String> parts = new java.util.ArrayList<>();
        while (matcher.find()) {
            parts.add(matcher.group(1) + "=" + matcher.group(2));
        }
        String[] fields = parts.toArray(new String[0]);
        Arrays.sort(fields);
        return new ToolCallKey(toolName, String.join(",", fields));
    }
}
