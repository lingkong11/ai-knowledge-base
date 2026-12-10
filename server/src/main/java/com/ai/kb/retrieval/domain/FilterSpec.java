package com.ai.kb.retrieval.domain;

import java.util.List;

/**
 * 构造器拒绝空租户与非正 topK，避免生成无租户约束的检索 SQL 造成越权。
 * kbIds/docTypes 为空表示不收窄该维度。
 */
public record FilterSpec(String tenantId, List<String> kbIds, List<String> docTypes, int topK) {

    public FilterSpec {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId 不能为空");
        }
        if (topK <= 0) {
            throw new IllegalArgumentException("topK 必须大于 0");
        }
        kbIds = kbIds == null ? List.of() : List.copyOf(kbIds);
        docTypes = docTypes == null ? List.of() : List.copyOf(docTypes);
    }
}
