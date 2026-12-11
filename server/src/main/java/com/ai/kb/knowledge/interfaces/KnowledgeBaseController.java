package com.ai.kb.knowledge.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.knowledge.application.CreateKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.FindKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.KnowledgeBaseNotFoundException;
import com.ai.kb.knowledge.application.ListKnowledgeBaseUseCase;
import com.ai.kb.knowledge.domain.KnowledgeBase;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeBaseController {

    private final CreateKnowledgeBaseUseCase createUseCase;
    private final ListKnowledgeBaseUseCase listUseCase;
    private final FindKnowledgeBaseUseCase findUseCase;
    private final TenantResolver tenantResolver;

    public KnowledgeBaseController(CreateKnowledgeBaseUseCase createUseCase,
                                   ListKnowledgeBaseUseCase listUseCase,
                                   FindKnowledgeBaseUseCase findUseCase,
                                   TenantResolver tenantResolver) {
        this.createUseCase = createUseCase;
        this.listUseCase = listUseCase;
        this.findUseCase = findUseCase;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public ResponseEntity<KnowledgeBaseDtos.KnowledgeBaseDto> create(
            @RequestBody KnowledgeBaseDtos.CreateRequest request) {
        String tenantId = tenantResolver.requirePrincipal().tenantId();
        int chunkSize = request.chunkSize() == null
                ? CreateKnowledgeBaseUseCase.DEFAULT_CHUNK_SIZE : request.chunkSize();
        int overlap = request.chunkOverlap() == null
                ? CreateKnowledgeBaseUseCase.DEFAULT_CHUNK_OVERLAP : request.chunkOverlap();
        KnowledgeBase kb = createUseCase.create(tenantId, request.name(), request.description(), chunkSize, overlap);
        return ResponseEntity.status(HttpStatus.CREATED).body(KnowledgeBaseDtos.KnowledgeBaseDto.of(kb));
    }

    @GetMapping
    public KnowledgeBaseDtos.ListResponse list() {
        String tenantId = tenantResolver.requirePrincipal().tenantId();
        return new KnowledgeBaseDtos.ListResponse(listUseCase.list(tenantId).stream()
                .map(KnowledgeBaseDtos.KnowledgeBaseDto::of).toList());
    }

    @GetMapping("/{id}")
    public KnowledgeBaseDtos.KnowledgeBaseDto find(@PathVariable String id) {
        String tenantId = tenantResolver.requirePrincipal().tenantId();
        return KnowledgeBaseDtos.KnowledgeBaseDto.of(findUseCase.find(id, tenantId));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<KnowledgeBaseDtos.ErrorDto> handleValidation(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(new KnowledgeBaseDtos.ErrorDto(exception.getMessage()));
    }

    @ExceptionHandler(KnowledgeBaseNotFoundException.class)
    public ResponseEntity<KnowledgeBaseDtos.ErrorDto> handleNotFound(KnowledgeBaseNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new KnowledgeBaseDtos.ErrorDto(exception.getMessage()));
    }
}
