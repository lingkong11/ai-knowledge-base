package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.TokenCounts;
import org.slf4j.MDC;

/**
 * 把模型返回的 usage 按 traceId 累加到 TokenMeter。没有 traceId 时跳过计量，
 * 不让可观测性逻辑改变主流程。
 */
public class MeteringLlmPort implements LlmPort {

    private final LlmPort delegate;
    private final TokenMeter meter;

    public MeteringLlmPort(LlmPort delegate, TokenMeter meter) {
        this.delegate = delegate;
        this.meter = meter;
    }

    public LlmPort delegate() {
        return delegate;
    }

    @Override
    public LlmResponse call(LlmRequest request) {
        LlmResponse response = delegate.call(request);
        record(response.usage());
        return response;
    }

    @Override
    public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
        delegate.stream(request, chunk -> {
            if (chunk != null && chunk.usage() != null) {
                record(chunk.usage());
            }
            sink.accept(chunk);
        });
    }

    private void record(com.ai.kb.modelgateway.domain.TokenUsage usage) {
        String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
        if (traceId == null || traceId.isBlank() || usage == null) {
            return;
        }
        meter.add(traceId, new TokenCounts(usage.promptTokens(), usage.completionTokens(), usage.totalTokens()));
    }
}
