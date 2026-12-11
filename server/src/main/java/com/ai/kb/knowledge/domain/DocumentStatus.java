package com.ai.kb.knowledge.domain;

public enum DocumentStatus {
    PENDING, COMPLETED, FAILED;

    public String value() {
        return name();
    }
}
