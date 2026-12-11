package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreateKnowledgeBaseUseCaseTest {

    private final List<KnowledgeBase> saved = new ArrayList<>();
    private final KnowledgeBaseStore store = new KnowledgeBaseStore() {
        @Override
        public void save(KnowledgeBase kb) {
            saved.add(kb);
        }

        @Override
        public Optional<KnowledgeBase> findById(String id, String tenantId) {
            return saved.stream().filter(k -> k.id().equals(id) && k.tenantId().equals(tenantId)).findFirst();
        }

        @Override
        public List<KnowledgeBase> listByTenant(String tenantId) {
            return saved.stream().filter(k -> k.tenantId().equals(tenantId)).toList();
        }
    };
    private final CreateKnowledgeBaseUseCase useCase = new CreateKnowledgeBaseUseCase(store);

    @Test
    void createsWithDefaultsAndPrincipalTenant() {
        KnowledgeBase created = useCase.create("t1", "产品文档", "");

        assertTrue(created.id().startsWith("kb-"));
        assertEquals("t1", created.tenantId());
        assertEquals(800, created.chunkSize());
        assertEquals(80, created.chunkOverlap());
        assertEquals(1, saved.size());
    }

    @Test
    void rejectsBlankName() {
        assertThrows(IllegalArgumentException.class, () -> useCase.create("t1", "  ", ""));
        assertTrue(saved.isEmpty());
    }

    @Test
    void rejectsTooLongDescription() {
        String longDesc = "x".repeat(501);
        assertThrows(IllegalArgumentException.class,
                () -> useCase.create("t1", "KB", longDesc));
        assertTrue(saved.isEmpty());
    }

    @Test
    void rejectsInvalidChunkConfig() {
        assertThrows(IllegalArgumentException.class, () -> useCase.create("t1", "KB", "", 100, 80));
        assertThrows(IllegalArgumentException.class, () -> useCase.create("t1", "KB", "", 800, 800));
        assertTrue(saved.isEmpty());
    }
}
