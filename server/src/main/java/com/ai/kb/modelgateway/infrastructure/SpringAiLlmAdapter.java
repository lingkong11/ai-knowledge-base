package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.TokenUsage;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 标准 Spring AI ChatClient 适配器。真实模型只走标准 API，不手写 HTTP 请求。
 */
public class SpringAiLlmAdapter implements LlmPort {

    private final ChatClient chatClient;
    private final String provider;
    private final long timeoutMs;

    public SpringAiLlmAdapter(ChatClient chatClient, String provider, long timeoutMs) {
        this.chatClient = chatClient;
        this.provider = provider;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public LlmResponse call(LlmRequest request) {
        ChatResponse response = Mono.fromCallable(() -> chatClient.prompt()
                        .system(request.system())
                        .user(request.user())
                        .call()
                        .chatResponse())
                .timeout(Duration.ofMillis(timeoutMs))
                .block();
        if (response == null || response.getResult() == null) {
            throw new IllegalStateException("模型返回空结果: " + provider);
        }
        String text = response.getResult().getOutput().getText();
        return new LlmResponse(text == null ? "" : text, provider, toUsage(response));
    }

    @Override
    public void stream(LlmRequest request, LlmStreamSink sink) {
        AtomicReference<TokenUsage> lastUsage = new AtomicReference<>();
        chatClient.prompt()
                .system(request.system())
                .user(request.user())
                .stream()
                .chatResponse()
                .timeout(Duration.ofMillis(timeoutMs))
                .doOnNext(response -> {
                    lastUsage.set(toUsage(response));
                    String text = response.getResult().getOutput().getText();
                    if (text != null && !text.isEmpty()) {
                        sink.accept(new LlmChunk(text, false));
                    }
                })
                .doOnComplete(() -> sink.accept(LlmChunk.end(lastUsage.get())))
                .blockLast();
    }

    private static TokenUsage toUsage(ChatResponse response) {
        Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
        if (usage == null) {
            return TokenUsage.of(0, 0);
        }
        int prompt = usage.getPromptTokens() == null ? 0 : usage.getPromptTokens();
        int completion = usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens();
        return TokenUsage.of(prompt, completion);
    }
}
