package com.ai.kb.knowledge.domain;

import java.util.List;
import java.util.Optional;

public interface KnowledgeBaseStore {
    void save(KnowledgeBase kb);

    Optional<KnowledgeBase> findById(String id, String tenantId);

    List<KnowledgeBase> listByTenant(String tenantId);
}
