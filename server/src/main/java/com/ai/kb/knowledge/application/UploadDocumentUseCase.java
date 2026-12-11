package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.BinaryFileStore;
import com.ai.kb.knowledge.domain.BinaryTextParser;
import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.knowledge.domain.DocumentStatus;
import com.ai.kb.knowledge.domain.DocumentStore;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.KnowledgeBase;
import com.ai.kb.knowledge.domain.ParsedDocument;
import com.ai.kb.shared.domain.BusinessConstants;

import java.time.Instant;
import java.util.UUID;

public class UploadDocumentUseCase {

    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;

    private final FindKnowledgeBaseUseCase findKb;
    private final DocumentStore documentStore;
    private final BinaryFileStore fileStore;
    private final BinaryTextParser parser;
    private final IngestUseCase ingestUseCase;

    public UploadDocumentUseCase(FindKnowledgeBaseUseCase findKb, DocumentStore documentStore,
                                 BinaryFileStore fileStore, BinaryTextParser parser,
                                 IngestUseCase ingestUseCase) {
        this.findKb = findKb;
        this.documentStore = documentStore;
        this.fileStore = fileStore;
        this.parser = parser;
        this.ingestUseCase = ingestUseCase;
    }

    public UploadResult upload(String tenantId, String kbId, String fileName, byte[] bytes) {
        if (fileName == null || fileName.isBlank() || bytes == null || bytes.length == 0
                || bytes.length > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(BusinessConstants.ERR_FILE_INVALID);
        }
        KnowledgeBase kb = findKb.find(kbId, tenantId);
        String docId = "doc-" + UUID.randomUUID().toString().replace("-", "");
        String objectKey;
        try {
            objectKey = fileStore.save(tenantId, kbId, docId, fileName, bytes);
        } catch (RuntimeException e) {
            throw new FileStorageException(BusinessConstants.ERR_FILE_STORAGE, e);
        }
        documentStore.save(new DocumentRecord(docId, tenantId, kbId, fileName, objectKey,
                DocumentStatus.PENDING.value(), "", 0, Instant.now()));
        try {
            String text = parser.parse(bytes);
            IngestResult result = ingestUseCase.ingest(
                    new ParsedDocument(docId, kbId, tenantId, fileName, text),
                    kb.chunkSize(), kb.chunkOverlap());
            documentStore.updateStatus(docId, tenantId, DocumentStatus.COMPLETED, "", result.chunkCount());
            return new UploadResult(docId, kbId, fileName, DocumentStatus.COMPLETED, result.chunkCount(), "");
        } catch (RuntimeException e) {
            String error = e.getMessage() == null ? e.toString() : e.getMessage();
            documentStore.updateStatus(docId, tenantId, DocumentStatus.FAILED, error, 0);
            return new UploadResult(docId, kbId, fileName, DocumentStatus.FAILED, 0, error);
        }
    }

    public record UploadResult(String documentId, String kbId, String fileName,
                               DocumentStatus status, int chunkCount, String error) {
    }
}
