package com.ai.kb.knowledge.domain;

import java.time.Instant;

public record KnowledgeBase(String id, String tenantId, String name, String description,
                            int chunkSize, int chunkOverlap, KnowledgeBaseStatus status,
                            Instant createdAt) {
}
