package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.modelgateway.application.ChatUseCase;
import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.infrastructure.LlmProperties;
import jakarta.validation.Valid;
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

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SSE 在独立线程推送，避免占用 Servlet 容器线程等待模型首块。
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatUseCase chatUseCase;
    private final TaskExecutor taskExecutor;
    private final LlmProperties llmProperties;
    private final TenantResolver tenantResolver;

    public ChatController(ChatUseCase chatUseCase,
                          @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor,
                          LlmProperties llmProperties, TenantResolver tenantResolver) {
        this.chatUseCase = chatUseCase;
        this.taskExecutor = taskExecutor;
        this.llmProperties = llmProperties;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public ChatDtos.ChatReply chat(@Valid @RequestBody ChatDtos.ChatRequest request) {
        LlmResponse response = chatUseCase.chat(tenantResolver.currentTenantId(null), request.question());
        return new ChatDtos.ChatReply(response.text(), response.provider(),
                new ChatDtos.UsageDto(response.usage().promptTokens(),
                        response.usage().completionTokens(), response.usage().totalTokens()));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String question) {
        SseEmitter emitter = new SseEmitter(60_000L);
        AtomicInteger streamedChars = new AtomicInteger();
        taskExecutor.execute(() -> {
            try {
                chatUseCase.stream(tenantResolver.currentTenantId(null), question, sink(emitter, streamedChars));
                emitter.complete();
            } catch (RuntimeException exception) {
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

    private LlmStreamSink sink(SseEmitter emitter, AtomicInteger streamedChars) {
        return new LlmStreamSink() {
            @Override
            public void accept(LlmChunk chunk) {
                try {
                    if (chunk.done()) {
                        emitter.send(SseEmitter.event().name("done")
                                .data(new ChatDtos.DoneDto(llmProperties.provider(), streamedChars.get())));
                    } else {
                        streamedChars.addAndGet(chunk.text().length());
                        emitter.send(SseEmitter.event().name("chunk")
                                .data(new ChatDtos.ChunkDto(chunk.text(), false)));
                    }
                } catch (IOException exception) {
                    throw new IllegalStateException("SSE 发送失败", exception);
                }
            }
        };
    }

    private static String summary(RuntimeException exception) {
        String message = exception.getMessage();
        return message == null ? exception.getClass().getSimpleName() : message;
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ChatDtos.ErrorDto> handleModelFailure(IllegalStateException exception) {
        return ResponseEntity.internalServerError().body(new ChatDtos.ErrorDto(exception.getMessage()));
    }
}
