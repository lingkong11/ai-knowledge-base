package com.ai.kb.shared.application;

import com.ai.kb.shared.domain.DegradeReason;
import com.ai.kb.shared.domain.TokenCounts;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 请求维度 token 计量器。按 traceId 聚合而非 ThreadLocal，兼容 SSE 异步线程。
 */
public final class TokenMeter {

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();

    public void register(String traceId, String tenantId, String userId) {
        if (traceId == null || traceId.isBlank()) {
            return;
        }
        entries.computeIfAbsent(traceId, key -> new Entry(tenantId, userId));
    }

    public void add(String traceId, TokenCounts counts) {
        if (traceId == null || traceId.isBlank() || counts == null || counts.totalTokens() <= 0) {
            return;
        }
        Entry entry = entries.computeIfAbsent(traceId, key -> new Entry("", null));
        entry.prompt.addAndGet(counts.promptTokens());
        entry.completion.addAndGet(counts.completionTokens());
    }

    public void markDegraded(String traceId, DegradeReason reason) {
        if (traceId == null || traceId.isBlank() || reason == null || reason == DegradeReason.NONE) {
            return;
        }
        Entry entry = entries.computeIfAbsent(traceId, key -> new Entry("", null));
        entry.reason = reason;
    }

    public Snapshot peek(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            return Snapshot.empty();
        }
        Entry entry = entries.get(traceId);
        return entry == null ? Snapshot.empty() : entry.snapshot();
    }

    public Snapshot drain(String traceId) {
        if (traceId == null || traceId.isBlank()) {
            return Snapshot.empty();
        }
        Entry entry = entries.remove(traceId);
        return entry == null ? Snapshot.empty() : entry.snapshot();
    }

    private static final class Entry {
        private final String tenantId;
        private final String userId;
        private final AtomicInteger prompt = new AtomicInteger();
        private final AtomicInteger completion = new AtomicInteger();
        private volatile DegradeReason reason = DegradeReason.NONE;

        private Entry(String tenantId, String userId) {
            this.tenantId = tenantId == null ? "" : tenantId;
            this.userId = userId;
        }

        private Snapshot snapshot() {
            DegradeReason current = reason;
            return new Snapshot(tenantId, userId,
                    new TokenCounts(prompt.get(), completion.get(), prompt.get() + completion.get()),
                    current != DegradeReason.NONE, current);
        }
    }

    public record Snapshot(String tenantId, String userId, TokenCounts counts,
                           boolean degraded, DegradeReason reason) {
        public static Snapshot empty() {
            return new Snapshot("", null, TokenCounts.empty(), false, DegradeReason.NONE);
        }
    }
}
