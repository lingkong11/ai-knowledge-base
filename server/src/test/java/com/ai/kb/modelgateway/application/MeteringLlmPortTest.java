package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.*;

class MeteringLlmPortTest {

    private static final LlmRequest REQUEST = new LlmRequest("system", "question");

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void recordsUsageFromCall() {
        TokenMeter meter = new TokenMeter();
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-call");
        MeteringLlmPort port = new MeteringLlmPort(
                callOnly(new LlmResponse("answer", "mock", TokenUsage.of(3, 4))), meter);

        assertEquals("answer", port.call(REQUEST).text());
        assertEquals(7, meter.drain("trace-call").counts().totalTokens());
    }

    @Test
    void recordsUsageFromStreamEndChunk() {
        TokenMeter meter = new TokenMeter();
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-stream");
        LlmPort delegate = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                sink.accept(new LlmChunk("片段", false));
                sink.accept(new LlmChunk("", true, TokenUsage.of(2, 5)));
            }
        };
        MeteringLlmPort port = new MeteringLlmPort(delegate, meter);

        port.stream(REQUEST, chunk -> { });

        assertEquals(7, meter.drain("trace-stream").counts().totalTokens());
    }

    @Test
    void missingTraceIdDoesNotBreakCall() {
        TokenMeter meter = new TokenMeter();
        MDC.clear();
        MeteringLlmPort port = new MeteringLlmPort(
                callOnly(new LlmResponse("answer", "mock", TokenUsage.of(3, 4))), meter);

        assertDoesNotThrow(() -> port.call(REQUEST));
        assertEquals(0, meter.drain("unused").counts().totalTokens());
    }

    private static LlmPort callOnly(LlmResponse response) {
        return new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                return response;
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                throw new UnsupportedOperationException();
            }
        };
    }
}
