package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.TokenUsage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryingLlmPortTest {

    private static final LlmRequest REQUEST = new LlmRequest("system", "问题");

    @Test
    void retriesBeforeFirstChunkThenSucceeds() {
        FailingPort delegate = new FailingPort(2, false);
        List<LlmChunk> chunks = new ArrayList<>();

        new RetryingLlmPort(delegate, 3, 1).stream(REQUEST, chunks::add);

        assertEquals(3, delegate.attempts);
        assertEquals(2, chunks.size());
        assertEquals("片段", chunks.get(0).text());
        assertTrue(chunks.get(1).done());
    }

    @Test
    void doesNotRetryAfterFirstChunk() {
        FailingPort delegate = new FailingPort(0, true);
        List<LlmChunk> chunks = new ArrayList<>();

        assertThrows(IllegalStateException.class,
                () -> new RetryingLlmPort(delegate, 3, 1).stream(REQUEST, chunks::add));

        assertEquals(1, delegate.attempts);
        assertEquals(1, chunks.size());
    }

    @Test
    void callRetriesAndEventuallySucceeds() {
        FailingPort delegate = new FailingPort(1, false);

        LlmResponse response = new RetryingLlmPort(delegate, 3, 1).call(REQUEST);

        assertEquals(2, delegate.attempts);
        assertEquals("回答", response.text());
    }

    @Test
    void exhaustedRetriesPropagateLastError() {
        FailingPort delegate = new FailingPort(9, false);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new RetryingLlmPort(delegate, 3, 1).call(REQUEST));

        assertEquals(3, delegate.attempts);
        assertTrue(error.getMessage().contains("模拟失败"));
    }

    private static class FailingPort implements LlmPort {
        private final int failuresBeforeSuccess;
        private final boolean failAfterFirstChunk;
        private int attempts;

        private FailingPort(int failuresBeforeSuccess, boolean failAfterFirstChunk) {
            this.failuresBeforeSuccess = failuresBeforeSuccess;
            this.failAfterFirstChunk = failAfterFirstChunk;
        }

        @Override
        public LlmResponse call(LlmRequest request) {
            attempts++;
            if (attempts <= failuresBeforeSuccess) {
                throw new IllegalStateException("模拟失败 " + attempts);
            }
            return new LlmResponse("回答", "stub", TokenUsage.of(1, 2));
        }

        @Override
        public void stream(LlmRequest request, LlmStreamSink sink) {
            attempts++;
            if (attempts <= failuresBeforeSuccess) {
                throw new IllegalStateException("模拟失败 " + attempts);
            }
            sink.accept(new LlmChunk("片段", false));
            if (failAfterFirstChunk) {
                throw new IllegalStateException("流中断");
            }
            sink.accept(LlmChunk.end());
        }
    }
}
