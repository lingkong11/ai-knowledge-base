package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.BinaryFileStore;
import com.ai.kb.knowledge.domain.BinaryTextParser;
import com.ai.kb.knowledge.domain.DocumentStore;
import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UploadDocumentUseCaseExtraTest {

    private final FindKnowledgeBaseUseCase findKb = mock(FindKnowledgeBaseUseCase.class);
    private final DocumentStore documentStore = mock(DocumentStore.class);
    private final BinaryFileStore fileStore = mock(BinaryFileStore.class);
    private final BinaryTextParser parser = mock(BinaryTextParser.class);
    private final IngestUseCase ingestUseCase = mock(IngestUseCase.class);
    private final KnowledgeBase kb = new KnowledgeBase("kb-1", "t1", "KB", "", 800, 80,
            KnowledgeBaseStatus.ACTIVE, Instant.now());

    private UploadDocumentUseCase useCase() {
        return new UploadDocumentUseCase(findKb, documentStore, fileStore, parser, ingestUseCase);
    }

    @Test
    void emptyBytesRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase().upload("t1", "kb-1", "a.txt", new byte[0]));
    }

    @Test
    void storageFailureBecomesFileStorageException() {
        when(findKb.find("kb-1", "t1")).thenReturn(kb);
        when(fileStore.save(eq("t1"), eq("kb-1"), anyString(), eq("a.txt"), any(byte[].class)))
                .thenThrow(new IllegalStateException("磁盘满"));

        assertThrows(FileStorageException.class,
                () -> useCase().upload("t1", "kb-1", "a.txt", new byte[]{1}));
    }
}
