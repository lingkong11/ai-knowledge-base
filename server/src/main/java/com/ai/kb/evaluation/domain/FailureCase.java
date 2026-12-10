package com.ai.kb.evaluation.domain;

/**
 * 单条失败样本：问题、归因与可读细节。
 */
public record FailureCase(String question, FailureCategory category, String detail) {
}
