package com.ai.kb.knowledge.interfaces;

import com.ai.kb.knowledge.application.UploadDocumentUseCase;

import java.util.List;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    public record DocumentDto(String documentId, String kbId, String fileName,
                              String status, int chunkCount, String error) {
        public static DocumentDto of(UploadDocumentUseCase.UploadResult result) {
            return new DocumentDto(result.documentId(), result.kbId(), result.fileName(),
                    result.status().value(), result.chunkCount(), result.error());
        }
    }

    public record ListResponse(List<DocumentDto> items) {
    }

    public record ErrorDto(String error) {
    }
}
