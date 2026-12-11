package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.shared.domain.DegradeReason;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

import java.util.function.Supplier;

/**
 * Resilience4j 程序化装饰器：Bulkhead 做并发准入，CircuitBreaker 做失败熔断。
 * 装饰顺序为 Bulkhead → CircuitBreaker → delegate，拒绝时返回可见原因码。
 */
public class ResilienceLlmPort implements LlmPort {

    private final LlmPort delegate;
    private final Bulkhead bulkhead;
    private final CircuitBreaker circuitBreaker;

    public ResilienceLlmPort(LlmPort delegate, Bulkhead bulkhead, CircuitBreaker circuitBreaker) {
        this.delegate = delegate;
        this.bulkhead = bulkhead;
        this.circuitBreaker = circuitBreaker;
    }

    @Override
    public LlmResponse call(LlmRequest request) {
        try {
            return decorate(() -> delegate.call(request)).get();
        } catch (BulkheadFullException exception) {
            throw new LlmRejectedException(DegradeReason.RATE_LIMITED, "模型并发调用超限", exception);
        } catch (CallNotPermittedException exception) {
            throw new LlmRejectedException(DegradeReason.CIRCUIT_OPEN, "模型熔断中", exception);
        }
    }

    @Override
    public void stream(LlmRequest request, LlmStreamSink sink) {
        try {
            decorate(() -> {
                delegate.stream(request, sink);
                return null;
            }).get();
        } catch (BulkheadFullException exception) {
            throw new LlmRejectedException(DegradeReason.RATE_LIMITED, "模型并发调用超限", exception);
        } catch (CallNotPermittedException exception) {
            throw new LlmRejectedException(DegradeReason.CIRCUIT_OPEN, "模型熔断中", exception);
        }
    }

    private <T> Supplier<T> decorate(Supplier<T> supplier) {
        return Bulkhead.decorateSupplier(bulkhead,
                () -> CircuitBreaker.decorateSupplier(circuitBreaker, supplier).get());
    }
}
