package com.ai.kb.shared.domain;

/**
 * 调用链路节点。业务语义固定，JDK-only。
 */
public enum CallNode {
    HTTP,
    RETRIEVAL,
    LLM,
    TOOL
}
