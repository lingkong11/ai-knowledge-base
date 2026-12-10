package com.ai.kb.shared.domain;

import java.util.List;

/**
 * 调用日志持久化端口。JDK-only。
 */
public interface CallLogStore {

    void append(CallLog log);

    List<CallLog> findByTraceId(String traceId, String tenantId);
}
