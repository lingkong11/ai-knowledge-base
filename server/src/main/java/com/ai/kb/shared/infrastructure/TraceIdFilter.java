package com.ai.kb.shared.infrastructure;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.ai.kb.shared.domain.BusinessConstants;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * 链路 ID 过滤器：入站透传或生成 traceId，写入 MDC 与响应头，退出时清理。
 * 异步分发重入时复用 request attribute，保证 SSE 线程链路一致。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String TRACE_ID = BusinessConstants.MDC_TRACE_ID;
    public static final String TRACE_ID_HEADER = BusinessConstants.HEADER_TRACE_ID;
    public static final String TRACE_ID_ATTRIBUTE = TraceIdFilter.class.getName() + ".TRACE_ID";
    public static final String TENANT_ID = BusinessConstants.MDC_TENANT_ID;
    public static final String USER_ID = BusinessConstants.MDC_USER_ID;

    private static final String HEX32 = "[0-9a-fA-F]{32}";

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = (String) request.getAttribute(TRACE_ID_ATTRIBUTE);
        if (traceId == null || traceId.isBlank()) {
            String inbound = request.getHeader(TRACE_ID_HEADER);
            traceId = inbound != null && inbound.matches(HEX32)
                    ? inbound.toLowerCase(java.util.Locale.ROOT)
                    : UUID.randomUUID().toString().replace("-", "");
            request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        }
        response.setHeader(TRACE_ID_HEADER, traceId);
        MDC.put(TRACE_ID, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TRACE_ID);
            MDC.remove(TENANT_ID);
            MDC.remove(USER_ID);
        }
    }
}
