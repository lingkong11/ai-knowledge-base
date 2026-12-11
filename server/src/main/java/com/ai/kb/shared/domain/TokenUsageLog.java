package com.ai.kb.shared.domain;

import java.time.Instant;

/**
 * 请求维度 token 用量记录。一次 HTTP 请求最多一条，按 (tenantId, traceId) 幂等。
 */
public record TokenUsageLog(String traceId, String tenantId, String userId,
                            int promptTokens, int completionTokens, int totalTokens,
                            boolean degraded, String reason, Instant createdAt) {
}
