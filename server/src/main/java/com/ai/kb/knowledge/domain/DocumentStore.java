package com.ai.kb.knowledge.domain;

import java.util.List;
import java.util.Optional;

public interface DocumentStore {
    void save(DocumentRecord doc);

    void updateStatus(String id, String tenantId, DocumentStatus status, String error, int chunkCount);

    Optional<DocumentRecord> findById(String id, String tenantId);

    List<DocumentRecord> listByKb(String kbId, String tenantId);
}
