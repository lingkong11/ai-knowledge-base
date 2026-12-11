package com.ai.kb.conversation.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.conversation.application.OneShotQueryUseCase;
import com.ai.kb.conversation.application.OneShotResult;
import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.modelgateway.infrastructure.LlmProperties;
import com.ai.kb.modelgateway.interfaces.ChatDtos;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 一问一办端点：query 仅 RAG 带来源回答；one-shot 再触发写工具提交申请（PAUSED 走审批）。
 */
@RestController
@RequestMapping("/api/conversation")
public class ConversationController {

    private final RagQueryUseCase rag;
    private final OneShotQueryUseCase oneShot;
    private final TenantResolver tenantResolver;
    private final TaskExecutor taskExecutor;
    private final LlmProperties llmProperties;

    public ConversationController(RagQueryUseCase rag, OneShotQueryUseCase oneShot,
                                  TenantResolver tenantResolver,
                                  @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                                  LlmProperties llmProperties) {
        this.rag = rag;
        this.oneShot = oneShot;
        this.tenantResolver = tenantResolver;
        this.taskExecutor = taskExecutor;
        this.llmProperties = llmProperties;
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

    /**
     * KB-AI-017：按知识库范围的流式 RAG。tenantId 在线程内求值为 spec 后封入异步任务，
     * 异步线程只拿 spec，不再读 SecurityContext（与 ChatController 模式一致）。
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String question,
                             @RequestParam(required = false) String kbIds,
                             @RequestParam(required = false) Integer topK) {
        if (question == null || question.isBlank() || question.length() > 4000) {
            throw new IllegalArgumentException("question 非法");
        }
        int resolvedTopK = topK == null || topK <= 0 ? 5 : topK;
        FilterSpec spec = spec(null, resolvedTopK, parseKbIds(kbIds), List.of());
        SseEmitter emitter = new SseEmitter(60_000L);
        AtomicInteger streamedChars = new AtomicInteger();
        taskExecutor.execute(() -> {
            try {
                RagQueryUseCase.StreamResult streamResult =
                        rag.stream(spec, question, new RagStreamSink(emitter, streamedChars));
                String reason = streamResult.reason() == null ? null : streamResult.reason().name();
                emitter.send(SseEmitter.event().name("done")
                        .data(new ChatDtos.DoneDto(llmProperties.provider(), streamedChars.get(),
                                streamResult.degraded(), reason)));
                emitter.complete();
            } catch (RuntimeException | IOException exception) {
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data(new ChatDtos.ErrorDto(summary(exception))));
                } catch (IOException ignored) {
                    // 客户端已断开时无需再写错误事件
                }
                emitter.completeWithError(exception);
            }
        });
        return emitter;
    }

    /** kbIds 逗号分隔：去空白、去重、保序；空串返回空列表（= 不收窄）。 */
    static List<String> parseKbIds(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .distinct()
                .toList();
    }

    private static String summary(Exception exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message;
    }

    private FilterSpec spec(String requestedTenantId, int topK, java.util.List<String> kbIds,
                            java.util.List<String> docTypes) {
        return new FilterSpec(tenantResolver.currentTenantId(requestedTenantId), kbIds, docTypes, topK);
    }

    /** 把领域 LlmChunk 适配为 SSE 事件，不在异步线程读取任何请求上下文。 */
    private final class RagStreamSink implements com.ai.kb.modelgateway.domain.LlmStreamSink {
        private final SseEmitter emitter;
        private final AtomicInteger streamedChars;

        private RagStreamSink(SseEmitter emitter, AtomicInteger streamedChars) {
            this.emitter = emitter;
            this.streamedChars = streamedChars;
        }

        @Override
        public void accept(com.ai.kb.modelgateway.domain.LlmChunk chunk) {
            try {
                if (chunk.done()) {
                    return;
                }
                streamedChars.addAndGet(chunk.text().length());
                emitter.send(SseEmitter.event().name("chunk")
                        .data(new ChatDtos.ChunkDto(chunk.text(), false)));
            } catch (IOException exception) {
                throw new IllegalStateException("SSE 发送失败", exception);
            }
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Void> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().build();
    }
}
