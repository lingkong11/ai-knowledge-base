package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.BinaryFileStore;
import com.ai.kb.knowledge.domain.BinaryTextParser;
import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStatus;
import com.ai.kb.knowledge.domain.DocumentStore;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStatus;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UploadDocumentUseCaseTest {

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
    void successfulUploadMarksCompletedWithChunkCount() {
        when(findKb.find("kb-1", "t1")).thenReturn(kb);
        when(fileStore.save(eq("t1"), eq("kb-1"), org.mockito.ArgumentMatchers.anyString(),
                eq("a.txt"), org.mockito.ArgumentMatchers.any(byte[].class)))
                .thenReturn("t1/kb-1/doc/a.txt");
        when(parser.parse(any())).thenReturn("正文");
        when(ingestUseCase.ingest(any(), eq(800), eq(80))).thenReturn(IngestResult.ok("doc", 3));

        UploadDocumentUseCase.UploadResult result = useCase().upload(
                "t1", "kb-1", "a.txt", "正文".getBytes(StandardCharsets.UTF_8));

        assertEquals(DocumentStatus.COMPLETED, result.status());
        assertEquals(3, result.chunkCount());
        verify(documentStore).save(any(DocumentRecord.class));
        verify(documentStore).updateStatus(eq(result.documentId()), eq("t1"),
                eq(DocumentStatus.COMPLETED), eq(""), eq(3));
    }

    @Test
    void ingestFailureMarksFailedWithoutThrowing() {
        when(findKb.find("kb-1", "t1")).thenReturn(kb);
        when(fileStore.save(eq("t1"), eq("kb-1"), org.mockito.ArgumentMatchers.anyString(),
                eq("a.txt"), org.mockito.ArgumentMatchers.any(byte[].class)))
                .thenReturn("t1/kb-1/doc/a.txt");
        when(parser.parse(any())).thenReturn("正文");
        when(ingestUseCase.ingest(any(), eq(800), eq(80)))
                .thenThrow(new IllegalStateException("向量化失败"));

        UploadDocumentUseCase.UploadResult result = useCase().upload(
                "t1", "kb-1", "a.txt", "正文".getBytes(StandardCharsets.UTF_8));

        assertEquals(DocumentStatus.FAILED, result.status());
        assertTrue(result.error().contains("向量化失败"));
        verify(documentStore).updateStatus(eq(result.documentId()), eq("t1"),
                eq(DocumentStatus.FAILED), any(), eq(0));
    }

    @Test
    void blankFileNameRejected() {
        when(findKb.find("kb-1", "t1")).thenReturn(kb);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> useCase().upload("t1", "kb-1", "  ", new byte[]{1}));
    }
}
