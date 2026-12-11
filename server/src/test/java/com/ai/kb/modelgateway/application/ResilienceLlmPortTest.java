package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.shared.domain.DegradeReason;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ResilienceLlmPortTest {

    private static final LlmRequest REQUEST = new LlmRequest("system", "question");

    @Test
    void bulkheadRejectsWhenNoConcurrentPermit() throws Exception {
        Bulkhead bulkhead = Bulkhead.of("bulkhead-test", BulkheadConfig.custom()
                .maxConcurrentCalls(1)
                .maxWaitDuration(Duration.ZERO)
                .build());
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        LlmPort blocking = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new LlmResponse("ok", "mock", TokenUsage.of(1, 1));
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                throw new UnsupportedOperationException();
            }
        };
        ResilienceLlmPort port = new ResilienceLlmPort(blocking, bulkhead, closedCircuitBreaker("bulkhead-cb"));

        Thread worker = new Thread(() -> port.call(REQUEST));
        worker.start();
        assertTrue(entered.await(5, TimeUnit.SECONDS));

        LlmRejectedException rejected = assertThrows(LlmRejectedException.class, () -> port.call(REQUEST));
        assertEquals(DegradeReason.RATE_LIMITED, rejected.reason());

        release.countDown();
        worker.join(5000);
    }

    @Test
    void circuitBreakerOpensAndHalfOpens() throws Exception {
        CircuitBreaker circuitBreaker = CircuitBreaker.of("cb-test", CircuitBreakerConfig.custom()
                .failureRateThreshold(50f)
                .minimumNumberOfCalls(2)
                .slidingWindowSize(2)
                .waitDurationInOpenState(Duration.ofMillis(150))
                .permittedNumberOfCallsInHalfOpenState(1)
                .build());
        LlmPort failing = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new IllegalStateException("provider down");
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
                throw new IllegalStateException("provider down");
            }
        };
        ResilienceLlmPort port = new ResilienceLlmPort(failing,
                openBulkhead("cb-bulkhead"), circuitBreaker);

        assertThrows(IllegalStateException.class, () -> port.call(REQUEST));
        assertThrows(IllegalStateException.class, () -> port.call(REQUEST));
        assertEquals(CircuitBreaker.State.OPEN, circuitBreaker.getState());

        LlmRejectedException rejected = assertThrows(LlmRejectedException.class, () -> port.call(REQUEST));
        assertEquals(DegradeReason.CIRCUIT_OPEN, rejected.reason());

        Thread.sleep(250);
        ResilienceLlmPort recovered = new ResilienceLlmPort(
                callOnly(new LlmResponse("ok", "mock", TokenUsage.of(1, 1))),
                openBulkhead("cb-recover"), circuitBreaker);
        assertEquals("ok", recovered.call(REQUEST).text());
        assertEquals(CircuitBreaker.State.CLOSED, circuitBreaker.getState());
    }

    private static Bulkhead openBulkhead(String name) {
        return Bulkhead.of(name, BulkheadConfig.custom().maxConcurrentCalls(4).build());
    }

    private static CircuitBreaker closedCircuitBreaker(String name) {
        return CircuitBreaker.of(name, CircuitBreakerConfig.ofDefaults());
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
