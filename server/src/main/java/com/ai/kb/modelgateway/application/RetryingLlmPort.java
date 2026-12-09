package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 首块前才允许重试：首块后重放会让客户端看到重复回答。
 */
public class RetryingLlmPort implements LlmPort {

    private final LlmPort delegate;
    private final int maxAttempts;
    private final long backoffMs;

    public RetryingLlmPort(LlmPort delegate, int maxAttempts, long backoffMs) {
        this.delegate = delegate;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.backoffMs = Math.max(0, backoffMs);
    }

    @Override
    public LlmResponse call(LlmRequest request) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return delegate.call(request);
            } catch (RuntimeException exception) {
                last = exception;
                if (attempt < maxAttempts) {
                    delay(attempt);
                }
            }
        }
        throw last;
    }

    @Override
    public void stream(LlmRequest request, LlmStreamSink sink) {
        AtomicBoolean firstChunk = new AtomicBoolean(false);
        AtomicBoolean sinkFailed = new AtomicBoolean(false);
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                delegate.stream(request, chunk -> {
                    if (!chunk.done() && !chunk.text().isEmpty()) {
                        firstChunk.set(true);
                    }
                    try {
                        sink.accept(chunk);
                    } catch (RuntimeException exception) {
                        sinkFailed.set(true);
                        throw exception;
                    }
                });
                return;
            } catch (RuntimeException exception) {
                last = exception;
                if (sinkFailed.get() || firstChunk.get() || attempt == maxAttempts) {
                    break;
                }
                delay(attempt);
            }
        }
        throw last;
    }

    private void delay(int failedAttempts) {
        long wait = backoffMs * (1L << Math.min(failedAttempts - 1, 10));
        if (wait <= 0) {
            return;
        }
        try {
            Thread.sleep(wait);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("退避等待被中断", exception);
        }
    }
}
