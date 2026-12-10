package com.ai.kb.shared.infrastructure;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class TraceIdFilterTest {

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    void generatesTraceIdAndWritesResponseHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> inChain = new AtomicReference<>();

        new TraceIdFilter().doFilter(request, response, new FilterChain() {
            @Override
            public void doFilter(ServletRequest req, ServletResponse res) {
                inChain.set(MDC.get(TraceIdFilter.TRACE_ID));
            }
        });

        String id = response.getHeader(TraceIdFilter.TRACE_ID_HEADER);
        assertNotNull(id);
        assertTrue(id.matches("[0-9a-f]{32}"), id);
        assertEquals(id, inChain.get());
        assertNull(MDC.get(TraceIdFilter.TRACE_ID), "MDC 必须在过滤器退出后清理");
    }

    @Test
    void propagatesInboundTraceIdVerbatim() throws Exception {
        String inbound = "0123456789abcdef0123456789abcdef";
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, inbound);
        MockHttpServletResponse response = new MockHttpServletResponse();

        new TraceIdFilter().doFilter(request, response, (req, res) -> {
            assertEquals(inbound, MDC.get(TraceIdFilter.TRACE_ID));
        });

        assertEquals(inbound, response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
    }

    @Test
    void invalidInboundTraceIdIsRegenerated() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, "not-a-valid-trace-id!");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new TraceIdFilter().doFilter(request, response, (req, res) -> {
            assertNotEquals("not-a-valid-trace-id!", MDC.get(TraceIdFilter.TRACE_ID));
        });

        assertTrue(response.getHeader(TraceIdFilter.TRACE_ID_HEADER).matches("[0-9a-f]{32}"));
    }

    @Test
    void asyncDispatchReusesTraceIdFromRequestAttribute() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        request.setAttribute(TraceIdFilter.TRACE_ID_ATTRIBUTE, "reused-id");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new TraceIdFilter().doFilter(request, response, (req, res) -> {
            assertEquals("reused-id", MDC.get(TraceIdFilter.TRACE_ID));
        });

        assertEquals("reused-id", response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
    }
}
