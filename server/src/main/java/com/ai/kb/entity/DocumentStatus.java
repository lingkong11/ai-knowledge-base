package com.ai.kb.entity;

/** 文档处理生命周期状态；持久化名与枚举名一致，历史别名由 converter 兼容。 */
public enum DocumentStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED;

    public static DocumentStatus fromDb(String value) {
        if (value == null || value.isBlank()) {
            return PENDING;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            if ("INDEXED".equalsIgnoreCase(value.trim())) {
                return COMPLETED;
            }
            return FAILED;
        }
    }
}
