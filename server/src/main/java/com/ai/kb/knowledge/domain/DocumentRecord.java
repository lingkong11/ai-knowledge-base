package com.ai.kb.knowledge.domain;

import java.time.Instant;

public record DocumentRecord(String id, String tenantId, String kbId, String fileName,
                             String objectKey, String status, String error,
                             int chunkCount, Instant createdAt) {
}
