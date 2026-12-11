package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.TokenUsage;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;

/**
 * 无密钥演示端口。多种措辞用于观察 LLM 采样的非确定性；测试可注入固定序号。
 */
public class MockLlmAdapter implements LlmPort {

    public static final List<String> ANSWERS = List.of(
            "答案一：差旅报销应在出差结束后 30 天内提交。",
            "答案二：报销单需在 30 天内提交，并附发票与行程单。",
            "答案三：制度要求 30 天内报销，附发票、行程单及审批记录。");

    private final IntSupplier indexSupplier;
    private final long chunkDelayMs;

    public MockLlmAdapter() {
        this(() -> ThreadLocalRandom.current().nextInt(ANSWERS.size()), 8L);
    }

    public MockLlmAdapter(IntSupplier indexSupplier, long chunkDelayMs) {
        this.indexSupplier = indexSupplier;
        this.chunkDelayMs = chunkDelayMs;
    }

    @Override
    public LlmResponse call(LlmRequest request) {
        String text = nextAnswer();
        int prompt = request.user() == null ? 0 : request.user().length();
        return new LlmResponse(text, com.ai.kb.shared.domain.ProviderKind.MOCK.configValue(),
                TokenUsage.of(prompt, text.length()));
    }

    @Override
    public void stream(LlmRequest request, LlmStreamSink sink) {
        String text = nextAnswer();
        for (int start = 0; start < text.length(); start += 4) {
            String part = text.substring(start, Math.min(start + 4, text.length()));
            delay();
            sink.accept(new LlmChunk(part, false));
        }
        int prompt = request.user() == null ? 0 : request.user().length();
        sink.accept(LlmChunk.end(TokenUsage.of(prompt, text.length())));
    }

    private String nextAnswer() {
        return ANSWERS.get(Math.floorMod(indexSupplier.getAsInt(), ANSWERS.size()));
    }

    private void delay() {
        if (chunkDelayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(chunkDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("mock 流式输出被中断", e);
        }
    }
}
