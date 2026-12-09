package com.ai.kb.service;

import com.ai.kb.entity.DocumentStatus;
import com.ai.kb.repository.DocumentChunkRepository;
import com.ai.kb.repository.DocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class DocumentServiceStatsTest {

    private DocumentRepository documentRepository;
    private DocumentService service;

    @BeforeEach
    void setUp() {
        documentRepository = Mockito.mock(DocumentRepository.class);
        service = new DocumentService(
                documentRepository,
                Mockito.mock(DocumentChunkRepository.class),
                Mockito.mock(EmbeddingService.class),
                Mockito.mock(KnowledgeBaseService.class),
                Mockito.mock(MinioService.class));
    }

    @Test
    void indexedCountUsesCompletedStatus() {
        UUID kbId = UUID.randomUUID();
        when(documentRepository.countByKnowledgeBaseId(kbId)).thenReturn(7L);
        when(documentRepository.countByStatusGrouped(kbId)).thenReturn(List.of(
                new Object[]{DocumentStatus.COMPLETED, 4L},
                new Object[]{DocumentStatus.PROCESSING, 2L},
                new Object[]{DocumentStatus.FAILED, 1L}));

        Map<String, Object> stats = service.getStats(kbId);

        assertEquals(7L, stats.get("total"));
        assertEquals(4L, stats.get("indexed"));
        assertEquals(2L, stats.get("processing"));
        assertEquals(1L, stats.get("failed"));
    }

    @Test
    void legacyStringRowsAreAlsoCounted() {
        UUID kbId = UUID.randomUUID();
        when(documentRepository.countByKnowledgeBaseId(kbId)).thenReturn(2L);
        when(documentRepository.countByStatusGrouped(kbId)).thenReturn(
                List.<Object[]>of(new Object[]{"INDEXED", 2L}));

        assertEquals(2L, service.getStats(kbId).get("indexed"));
    }
}
