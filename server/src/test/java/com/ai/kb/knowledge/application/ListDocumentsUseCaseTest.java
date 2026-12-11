package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStatus;
import com.ai.kb.knowledge.domain.DocumentStore;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListDocumentsUseCaseTest {

    private final DocumentStore store = new DocumentStore() {
        @Override
        public void save(DocumentRecord doc) {
        }

        @Override
        public void updateStatus(String id, String tenantId, DocumentStatus status, String error, int chunkCount) {
        }

        @Override
        public java.util.Optional<DocumentRecord> findById(String id, String tenantId) {
            return java.util.Optional.empty();
        }

        @Override
        public List<DocumentRecord> listByKb(String kbId, String tenantId) {
            if (!"t1".equals(tenantId)) {
                return List.of();
            }
            return List.of(new DocumentRecord("doc-1", "t1", kbId, "a.txt", "key",
                    DocumentStatus.COMPLETED.value(), "", 2, Instant.now()));
        }
    };
    private final ListDocumentsUseCase useCase = new ListDocumentsUseCase(store);

    @Test
    void listsOnlyTenantScopedRows() {
        assertEquals(1, useCase.list("t1", "kb-1").size());
        assertTrue(useCase.list("t2", "kb-1").isEmpty());
    }
}
