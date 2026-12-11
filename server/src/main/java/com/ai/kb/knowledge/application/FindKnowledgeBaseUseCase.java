package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
import com.ai.kb.shared.domain.BusinessConstants;

public class FindKnowledgeBaseUseCase {

    private final KnowledgeBaseStore store;

    public FindKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        this.store = store;
    }

    public KnowledgeBase find(String id, String tenantId) {
        return store.findById(id, tenantId)
                .orElseThrow(() -> new KnowledgeBaseNotFoundException(BusinessConstants.ERR_KB_NOT_FOUND));
    }
}
