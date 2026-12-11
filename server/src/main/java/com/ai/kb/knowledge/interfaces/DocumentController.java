package com.ai.kb.knowledge.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.knowledge.application.FileStorageException;
import com.ai.kb.knowledge.application.FindKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.KnowledgeBaseNotFoundException;
import com.ai.kb.knowledge.application.ListDocumentsUseCase;
import com.ai.kb.knowledge.application.UploadDocumentUseCase;
import com.ai.kb.knowledge.domain.DocumentRecord;
import com.ai.kb.shared.domain.BusinessConstants;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/knowledge-bases/{kbId}/documents")
public class DocumentController {

    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "doc", "docx", "xls", "xlsx", "md", "txt", "html");

    private final UploadDocumentUseCase uploadUseCase;
    private final ListDocumentsUseCase listUseCase;
    private final FindKnowledgeBaseUseCase findKb;
    private final TenantResolver tenantResolver;

    public DocumentController(UploadDocumentUseCase uploadUseCase, ListDocumentsUseCase listUseCase,
                              FindKnowledgeBaseUseCase findKb, TenantResolver tenantResolver) {
        this.uploadUseCase = uploadUseCase;
        this.listUseCase = listUseCase;
        this.findKb = findKb;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public ResponseEntity<DocumentDtos.DocumentDto> upload(@PathVariable String kbId,
                                                           @RequestParam("file") MultipartFile file) {
        String fileName = file.getOriginalFilename();
        if (fileName == null || !ALLOWED_EXT.contains(extension(fileName))
                || file.getSize() > UploadDocumentUseCase.MAX_FILE_SIZE) {
            throw new IllegalArgumentException(BusinessConstants.ERR_FILE_INVALID);
        }
        String tenantId = tenantResolver.requirePrincipal().tenantId();
        try {
            UploadDocumentUseCase.UploadResult result = uploadUseCase.upload(
                    tenantId, kbId, fileName, file.getBytes());
            return ResponseEntity.status(HttpStatus.CREATED).body(DocumentDtos.DocumentDto.of(result));
        } catch (java.io.IOException e) {
            throw new FileStorageException(BusinessConstants.ERR_FILE_STORAGE, e);
        }
    }

    @GetMapping
    public DocumentDtos.ListResponse list(@PathVariable String kbId) {
        String tenantId = tenantResolver.requirePrincipal().tenantId();
        findKb.find(kbId, tenantId);
        return new DocumentDtos.ListResponse(listUseCase.list(tenantId, kbId).stream()
                .map(this::toDto).toList());
    }

    private DocumentDtos.DocumentDto toDto(DocumentRecord doc) {
        return new DocumentDtos.DocumentDto(doc.id(), doc.kbId(), doc.fileName(), doc.status(),
                doc.chunkCount(), doc.error());
    }

    private String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<DocumentDtos.ErrorDto> handleValidation(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(new DocumentDtos.ErrorDto(exception.getMessage()));
    }

    @ExceptionHandler(KnowledgeBaseNotFoundException.class)
    public ResponseEntity<DocumentDtos.ErrorDto> handleNotFound(KnowledgeBaseNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new DocumentDtos.ErrorDto(exception.getMessage()));
    }

    @ExceptionHandler(FileStorageException.class)
    public ResponseEntity<DocumentDtos.ErrorDto> handleStorage(FileStorageException exception) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new DocumentDtos.ErrorDto(exception.getMessage()));
    }
}
