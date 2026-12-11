package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;

import java.util.List;

public class ListKnowledgeBaseUseCase {

    private final KnowledgeBaseStore store;

    public ListKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        this.store = store;
    }

    public List<KnowledgeBase> list(String tenantId) {
        return store.listByTenant(tenantId);
    }
}
