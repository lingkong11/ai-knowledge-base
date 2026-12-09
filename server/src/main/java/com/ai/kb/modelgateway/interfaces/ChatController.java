package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.modelgateway.application.ChatUseCase;
import com.ai.kb.modelgateway.domain.LlmResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat API：非流式入口。SSE 入口在 KB-AI-001 T2 追加。
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatUseCase chatUseCase;

    public ChatController(ChatUseCase chatUseCase) {
        this.chatUseCase = chatUseCase;
    }

    @PostMapping
    public ChatDtos.ChatReply chat(@Valid @RequestBody ChatDtos.ChatRequest request) {
        LlmResponse response = chatUseCase.chat(request.question());
        return new ChatDtos.ChatReply(response.text(), response.provider(),
                new ChatDtos.UsageDto(response.usage().promptTokens(),
                        response.usage().completionTokens(), response.usage().totalTokens()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ChatDtos.ErrorDto> handleModelFailure(IllegalStateException exception) {
        return ResponseEntity.internalServerError().body(new ChatDtos.ErrorDto(exception.getMessage()));
    }
}
