package com.ai.kb.shared.domain;

import java.util.List;

/**
 * 写入必须按 (tenantId, traceId) 幂等，查询必须显式带 tenantId，
 * 避免请求级 token 用量在租户间可见或被重复 flush 放大。
 */
public interface TokenUsageStore {

    void append(TokenUsageLog log);

    List<TokenUsageLog> findByTraceId(String traceId, String tenantId);
}
