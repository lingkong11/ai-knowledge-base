package com.ai.kb.knowledge.domain;

/**
 * tenantId 与 kbId 在入库时冗余写入每个切片，供检索层做 SQL 下推预过滤。
 */
public record ParsedDocument(String id, String kbId, String tenantId, String fileName, String rawText) {
}
