package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStatus;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
import com.ai.kb.shared.domain.BusinessConstants;

import java.time.Instant;
import java.util.UUID;

public class CreateKnowledgeBaseUseCase {

    public static final int DEFAULT_CHUNK_SIZE = 800;
    public static final int DEFAULT_CHUNK_OVERLAP = 80;

    private final KnowledgeBaseStore store;

    public CreateKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        this.store = store;
    }

    public KnowledgeBase create(String tenantId, String name, String description) {
        return create(tenantId, name, description, DEFAULT_CHUNK_SIZE, DEFAULT_CHUNK_OVERLAP);
    }

    public KnowledgeBase create(String tenantId, String name, String description,
                                int chunkSize, int chunkOverlap) {
        if (name == null || name.isBlank() || name.trim().length() > 100) {
            throw new IllegalArgumentException(BusinessConstants.ERR_KB_NAME_INVALID);
        }
        if (description != null && description.length() > 500) {
            throw new IllegalArgumentException(BusinessConstants.ERR_KB_DESC_TOO_LONG);
        }
        if (chunkSize < 200 || chunkSize > 4000 || chunkOverlap < 0 || chunkOverlap >= chunkSize) {
            throw new IllegalArgumentException(BusinessConstants.ERR_KB_CHUNK_INVALID);
        }
        KnowledgeBase kb = new KnowledgeBase(
                "kb-" + UUID.randomUUID().toString().replace("-", ""),
                tenantId, name.trim(), description == null ? "" : description.trim(),
                chunkSize, chunkOverlap, KnowledgeBaseStatus.ACTIVE, Instant.now());
        store.save(kb);
        return kb;
    }
}
