package com.ai.kb.shared.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.TokenUsageLog;
import com.ai.kb.shared.domain.TokenUsageStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Instant;

/**
 * KB-AI-006：请求结束时把本请求的 token 用量落到 token_usage_log。
 * 计量/落库失败只记 warn，不改变主流程。
 */
public class TokenMeterInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(TokenMeterInterceptor.class);

    private final TokenMeter meter;
    private final TokenUsageStore store;

    public TokenMeterInterceptor(TokenMeter meter, TokenUsageStore store) {
        this.meter = meter;
        this.store = store;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            return true;
        }
        AuthPrincipal principal = principalOrNull();
        meter.register(traceId,
                principal == null ? "" : principal.tenantId(),
                principal == null ? null : principal.username());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            return;
        }
        TokenMeter.Snapshot snapshot = meter.drain(traceId);
        if (snapshot.counts().totalTokens() <= 0) {
            return;
        }
        try {
            store.append(new TokenUsageLog(
                    traceId,
                    snapshot.tenantId(),
                    snapshot.userId(),
                    snapshot.counts().promptTokens(),
                    snapshot.counts().completionTokens(),
                    snapshot.counts().totalTokens(),
                    snapshot.degraded(),
                    snapshot.degraded() ? snapshot.reason().name() : null,
                    Instant.now()));
        } catch (RuntimeException failure) {
            log.warn("token 用量落库失败: {}", failure.getMessage());
        }
    }

    private static AuthPrincipal principalOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof AuthPrincipal principal ? principal : null;
    }
}
