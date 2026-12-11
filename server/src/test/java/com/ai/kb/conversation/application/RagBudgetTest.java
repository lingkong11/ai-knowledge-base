package com.ai.kb.conversation.application;

import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.modelgateway.application.TokenBudgetGuard;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.modelgateway.infrastructure.TokenBudgetProperties;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.DegradeReason;
import com.ai.kb.shared.domain.TokenCounts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class RagBudgetTest {

    private static final FilterSpec SPEC = new FilterSpec("t1", List.of(), List.of(), 5);
    private static final List<RetrievedChunk> HITS = List.of(
            new RetrievedChunk("c1", "d1", "差旅标准", 0.9, "差旅.pdf"));

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void overTotalBudgetSkipsModelAndReturnsVisibleDegrade() {
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-budget");
        TokenMeter meter = new TokenMeter();
        meter.register("trace-budget", "t1", "admin");
        meter.add("trace-budget", TokenCounts.of(100, 100));
        AtomicInteger calls = new AtomicInteger();
        LlmPort port = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                calls.incrementAndGet();
                return new LlmResponse("不应调用", "mock", TokenUsage.of(1, 1));
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                calls.incrementAndGet();
            }
        };
        RagQueryUseCase useCase = useCase(port, meter, new TokenBudgetProperties(10_000, 50, 4));

        RagAnswer answer = useCase.answer(SPEC, "差旅标准是多少？");

        assertEquals(0, calls.get());
        assertTrue(answer.degraded());
        assertEquals(DegradeReason.TOKEN_BUDGET.name(), answer.reason());
        assertTrue(answer.answer().contains("TOKEN_BUDGET"));
        assertEquals(DegradeReason.TOKEN_BUDGET, meter.drain("trace-budget").reason());
    }

    @Test
    void streamReturnsDegradeResult() {
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-stream-budget");
        TokenMeter meter = new TokenMeter();
        meter.register("trace-stream-budget", "t1", "admin");
        meter.add("trace-stream-budget", TokenCounts.of(100, 100));
        RagQueryUseCase useCase = useCase(new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new AssertionError("不应调用模型");
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                throw new AssertionError("不应调用模型");
            }
        }, meter, new TokenBudgetProperties(10_000, 50, 4));

        RagQueryUseCase.StreamResult result = useCase.stream(SPEC, "问题", chunk -> { });

        assertTrue(result.degraded());
        assertEquals(DegradeReason.TOKEN_BUDGET, result.reason());
    }

    private static RagQueryUseCase useCase(LlmPort port, TokenMeter meter, TokenBudgetProperties properties) {
        return new RagQueryUseCase(
                (spec, question) -> HITS,
                new PromptRenderer(),
                port,
                null,
                null,
                new TokenBudgetGuard(meter, properties),
                new ContextTruncator());
    }
}
