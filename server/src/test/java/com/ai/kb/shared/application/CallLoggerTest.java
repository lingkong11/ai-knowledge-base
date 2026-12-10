package com.ai.kb.shared.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallLogStore;
import com.ai.kb.shared.domain.CallNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CallLoggerTest {

    private final List<CallLog> appended = new ArrayList<>();
    private final CallLogStore store = new CallLogStore() {
        @Override
        public void append(CallLog log) {
            appended.add(log);
        }

        @Override
        public List<CallLog> findByTraceId(String traceId, String tenantId) {
            return appended.stream()
                    .filter(l -> l.traceId().equals(traceId) && l.tenantId().equals(tenantId))
                    .toList();
        }
    };

    @BeforeEach
    void setUp() {
        MDC.put("traceId", "trace-1");
        AuthPrincipal principal = new AuthPrincipal("u1", "t1", "admin", TenantRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordsSuccessWithPrincipalFromSecurityContext() {
        new CallLogger(store).record(CallNode.RETRIEVAL, "POST", "/api/search", 15L, true, null);

        assertEquals(1, appended.size());
        CallLog log = appended.get(0);
        assertEquals("trace-1", log.traceId());
        assertEquals("t1", log.tenantId());
        assertEquals("admin", log.userId());
        assertEquals(CallNode.RETRIEVAL, log.node());
        assertEquals(15L, log.durationMs());
        assertTrue(log.success());
    }

    @Test
    void recordsFailureWithSimpleErrorCode() {
        new CallLogger(store).record(CallNode.LLM, "POST", "/api/chat", 7L, false,
                new IllegalStateException("boom with secret"));

        assertEquals("IllegalStateException", appended.get(0).errorCode());
    }

    @Test
    void swallowsStoreFailures() {
        CallLogStore broken = new CallLogStore() {
            @Override
            public void append(CallLog log) {
                throw new RuntimeException("db down");
            }

            @Override
            public List<CallLog> findByTraceId(String traceId, String tenantId) {
                return List.of();
            }
        };
        assertDoesNotThrow(() -> new CallLogger(broken).record(CallNode.HTTP, "GET", "/api/health", 1L, true, null));
    }

    @Test
    void unauthenticatedUseCaseFallsBackToEmptyTenant() {
        SecurityContextHolder.clearContext();
        new CallLogger(store).record(CallNode.HTTP, "GET", "/api/health", 1L, true, null);
        assertEquals("", appended.get(0).tenantId());
        assertNull(appended.get(0).userId());
    }
}
