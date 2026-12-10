package com.ai.kb.shared.domain;

/**
 * 模型/向量 provider 标识。configValue 与配置、日志中的既有字符串保持一致。
 */
public enum ProviderKind {
    MOCK("mock"),
    DASHSCOPE("dashscope"),
    OPENAI("openai"),
    DEEPSEEK("deepseek");

    private final String configValue;

    ProviderKind(String configValue) {
        this.configValue = configValue;
    }

    public String configValue() {
        return configValue;
    }

    public static ProviderKind fromConfig(String value) {
        if (value == null || value.isBlank()) {
            return MOCK;
        }
        for (ProviderKind kind : values()) {
            if (kind.configValue.equalsIgnoreCase(value)) {
                return kind;
            }
        }
        throw new IllegalArgumentException("未知 provider: " + value);
    }

    /**
     * 未知值返回 null，供工厂保留自身原有的异常类型与消息。
     */
    public static ProviderKind fromConfigOrNull(String value) {
        if (value == null || value.isBlank()) {
            return MOCK;
        }
        for (ProviderKind kind : values()) {
            if (kind.configValue.equalsIgnoreCase(value)) {
                return kind;
            }
        }
        return null;
    }
}
