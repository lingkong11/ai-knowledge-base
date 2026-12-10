package com.ai.kb.shared.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class CallLogTest {

    @Test
    void carriesTraceTenantAndNodeMetadata() {
        Instant now = Instant.parse("2026-12-10T10:00:00Z");
        CallLog log = new CallLog("trace-1", "t1", "admin", CallNode.HTTP,
                "GET", "/api/health", 12L, true, null, now);

        assertEquals("trace-1", log.traceId());
        assertEquals("t1", log.tenantId());
        assertEquals("admin", log.userId());
        assertEquals(CallNode.HTTP, log.node());
        assertEquals("GET", log.method());
        assertEquals("/api/health", log.path());
        assertEquals(12L, log.durationMs());
        assertTrue(log.success());
        assertNull(log.errorCode());
        assertEquals(now, log.createdAt());
    }

    @Test
    void recordsFailureErrorCode() {
        CallLog log = new CallLog("t", "t1", null, CallNode.TOOL,
                "POST", "/api/agent/call", 3L, false, "IllegalArgumentException", Instant.now());
        assertFalse(log.success());
        assertEquals("IllegalArgumentException", log.errorCode());
    }
}
