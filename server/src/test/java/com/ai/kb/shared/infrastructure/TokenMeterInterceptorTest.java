package com.ai.kb.shared.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.TokenCounts;
import com.ai.kb.shared.domain.TokenUsageLog;
import com.ai.kb.shared.domain.TokenUsageStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TokenMeterInterceptorTest {

    private final TokenMeter meter = new TokenMeter();
    private final List<TokenUsageLog> written = new ArrayList<>();
    private final TokenUsageStore store = new TokenUsageStore() {
        @Override
        public void append(TokenUsageLog log) {
            written.add(log);
        }

        @Override
        public List<TokenUsageLog> findByTraceId(String traceId, String tenantId) {
            return List.of();
        }
    };
    private final TokenMeterInterceptor interceptor = new TokenMeterInterceptor(meter, store);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void setUp() {
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-1");
        AuthPrincipal principal = new AuthPrincipal("u1", "t1", "admin", TenantRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void writesAccumulatedUsageOnCompletion() throws Exception {
        assertTrue(interceptor.preHandle(request, response, new Object()));
        meter.add("trace-1", TokenCounts.of(3, 4));
        interceptor.afterCompletion(request, response, new Object(), null);

        assertEquals(1, written.size());
        assertEquals("trace-1", written.get(0).traceId());
        assertEquals("t1", written.get(0).tenantId());
        assertEquals("admin", written.get(0).userId());
        assertEquals(7, written.get(0).totalTokens());
    }

    @Test
    void noUsageDoesNotWrite() throws Exception {
        interceptor.preHandle(request, response, new Object());
        interceptor.afterCompletion(request, response, new Object(), null);

        assertTrue(written.isEmpty());
    }

    @Test
    void storeFailureDoesNotBreakCompletion() throws Exception {
        TokenUsageStore broken = new TokenUsageStore() {
            @Override
            public void append(TokenUsageLog log) {
                throw new IllegalStateException("db down");
            }

            @Override
            public List<TokenUsageLog> findByTraceId(String traceId, String tenantId) {
                return List.of();
            }
        };
        TokenMeterInterceptor failing = new TokenMeterInterceptor(meter, broken);
        failing.preHandle(request, response, new Object());
        meter.add("trace-1", TokenCounts.of(1, 1));

        assertDoesNotThrow(() -> failing.afterCompletion(request, response, new Object(), null));
    }
}
