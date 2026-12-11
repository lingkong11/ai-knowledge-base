package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStore;

import java.util.List;

public class ListDocumentsUseCase {

    private final DocumentStore store;

    public ListDocumentsUseCase(DocumentStore store) {
        this.store = store;
    }

    public List<DocumentRecord> list(String tenantId, String kbId) {
        return store.listByKb(kbId, tenantId);
    }
}
