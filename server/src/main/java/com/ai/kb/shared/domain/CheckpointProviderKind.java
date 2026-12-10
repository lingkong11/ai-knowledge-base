package com.ai.kb.shared.domain;

/**
 * checkpoint 存储 provider。configValue 与 @ConditionalOnProperty 的既有值一致。
 */
public enum CheckpointProviderKind {
    POSTGRES("postgres"),
    MEMORY("memory");

    private final String configValue;

    CheckpointProviderKind(String configValue) {
        this.configValue = configValue;
    }

    public String configValue() {
        return configValue;
    }
}
