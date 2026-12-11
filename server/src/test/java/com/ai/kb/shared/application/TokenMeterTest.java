package com.ai.kb.shared.application;

import com.ai.kb.shared.domain.DegradeReason;
import com.ai.kb.shared.domain.TokenCounts;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class TokenMeterTest {

    @Test
    void aggregatesByTraceIdAndDrains() {
        TokenMeter meter = new TokenMeter();
        meter.register("trace-1", "t1", "admin");
        meter.add("trace-1", TokenCounts.of(3, 4));
        meter.add("trace-1", TokenCounts.of(1, 2));

        TokenMeter.Snapshot snapshot = meter.drain("trace-1");
        assertEquals("t1", snapshot.tenantId());
        assertEquals("admin", snapshot.userId());
        assertEquals(4, snapshot.counts().promptTokens());
        assertEquals(6, snapshot.counts().completionTokens());
        assertEquals(10, snapshot.counts().totalTokens());
        assertEquals(0, meter.drain("trace-1").counts().totalTokens());
    }

    @Test
    void asyncAddDoesNotMixTraceIds() throws Exception {
        TokenMeter meter = new TokenMeter();
        meter.register("a", "t1", "admin");
        meter.register("b", "t2", "member");

        CompletableFuture<Void> first = CompletableFuture.runAsync(() -> meter.add("a", TokenCounts.of(10, 0)));
        CompletableFuture<Void> second = CompletableFuture.runAsync(() -> meter.add("b", TokenCounts.of(0, 5)));
        CompletableFuture.allOf(first, second).join();

        assertEquals(10, meter.drain("a").counts().totalTokens());
        assertEquals(5, meter.drain("b").counts().totalTokens());
    }

    @Test
    void degradedReasonIsCarried() {
        TokenMeter meter = new TokenMeter();
        meter.register("trace-1", "t1", "admin");
        meter.add("trace-1", TokenCounts.of(1, 1));
        meter.markDegraded("trace-1", DegradeReason.CONTEXT_TRUNCATED);

        TokenMeter.Snapshot snapshot = meter.drain("trace-1");
        assertTrue(snapshot.degraded());
        assertEquals(DegradeReason.CONTEXT_TRUNCATED, snapshot.reason());
    }

    @Test
    void peekDoesNotConsumeAccumulatedUsage() {
        TokenMeter meter = new TokenMeter();
        meter.register("trace-1", "t1", "admin");
        meter.add("trace-1", TokenCounts.of(2, 3));

        assertEquals(5, meter.peek("trace-1").counts().totalTokens());
        assertEquals(5, meter.drain("trace-1").counts().totalTokens());
    }

    @Test
    void ignoresBlanksAndZeroUsage() {
        TokenMeter meter = new TokenMeter();
        meter.add(null, TokenCounts.of(5, 5));
        meter.add("", TokenCounts.of(5, 5));
        meter.add("trace-1", TokenCounts.of(0, 0));

        assertEquals(0, meter.drain("").counts().totalTokens());
        assertEquals(0, meter.drain("trace-1").counts().totalTokens());
    }
}
