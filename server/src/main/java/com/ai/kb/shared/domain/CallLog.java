package com.ai.kb.shared.domain;

import java.time.Instant;

/**
 * 一次调用链节点日志。只含元数据，不含正文/密钥/堆栈。JDK-only。
 */
public record CallLog(
        String traceId,
        String tenantId,
        String userId,
        CallNode node,
        String method,
        String path,
        long durationMs,
        boolean success,
        String errorCode,
        Instant createdAt
) {
}
