package com.ai.kb.conversation.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.conversation.application.OneShotQueryUseCase;
import com.ai.kb.conversation.application.OneShotResult;
import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.retrieval.domain.FilterSpec;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 一问一办端点：query 仅 RAG 带来源回答；one-shot 再触发写工具提交申请（PAUSED 走审批）。
 */
@RestController
@RequestMapping("/api/conversation")
public class ConversationController {

    private final RagQueryUseCase rag;
    private final OneShotQueryUseCase oneShot;
    private final TenantResolver tenantResolver;

    public ConversationController(RagQueryUseCase rag, OneShotQueryUseCase oneShot,
                                  TenantResolver tenantResolver) {
        this.rag = rag;
        this.oneShot = oneShot;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping("/query")
    public RagAnswer query(@Valid @RequestBody ConversationDtos.QueryRequest request) {
        return rag.answer(spec(request.tenantId(), request.topK(), request.kbIds(), request.docTypes()),
                request.question());
    }

    @PostMapping("/one-shot")
    public OneShotResult oneShot(@Valid @RequestBody ConversationDtos.OneShotRequest request) {
        return oneShot.run(spec(request.tenantId(), request.topK(), List.of(), List.of()),
                request.question(), request.threadId());
    }

    private FilterSpec spec(String requestedTenantId, int topK, java.util.List<String> kbIds,
                            java.util.List<String> docTypes) {
        return new FilterSpec(tenantResolver.currentTenantId(requestedTenantId), kbIds, docTypes, topK);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Void> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().build();
    }
}
