package com.ai.kb.knowledge.interfaces;

import com.ai.kb.knowledge.domain.KnowledgeBase;

import java.time.Instant;
import java.util.List;

public final class KnowledgeBaseDtos {

    private KnowledgeBaseDtos() {
    }

    public record CreateRequest(String name, String description, Integer chunkSize, Integer chunkOverlap) {
    }

    public record KnowledgeBaseDto(String id, String tenantId, String name, String description,
                                   int chunkSize, int chunkOverlap, String status, Instant createdAt) {
        public static KnowledgeBaseDto of(KnowledgeBase kb) {
            return new KnowledgeBaseDto(kb.id(), kb.tenantId(), kb.name(), kb.description(),
                    kb.chunkSize(), kb.chunkOverlap(), kb.status().value(), kb.createdAt());
        }
    }

    public record ListResponse(List<KnowledgeBaseDto> items) {
    }

    public record ErrorDto(String error) {
    }
}
