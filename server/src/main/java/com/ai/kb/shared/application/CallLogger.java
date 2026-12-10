package com.ai.kb.shared.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallLogStore;
import com.ai.kb.shared.domain.CallNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;

/**
 * 调用日志门面：从 MDC 取 traceId、从 SecurityContext 取 principal，计时落库。
 * 日志失败被吞掉，绝不改变主流程行为。
 */
public class CallLogger {

    private static final Logger log = LoggerFactory.getLogger(CallLogger.class);

    private final CallLogStore store;

    public CallLogger(CallLogStore store) {
        this.store = store;
    }

    public void record(CallNode node, String method, String path, long durationMs,
                       boolean success, Throwable error) {
        try {
            String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
            String tenantId = "";
            String userId = null;
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
                tenantId = principal.tenantId();
                userId = principal.username();
            }
            String errorCode = error == null ? null : error.getClass().getSimpleName();
            store.append(new CallLog(traceId == null ? "" : traceId, tenantId, userId,
                    node, method, path, durationMs, success, errorCode, Instant.now()));
        } catch (RuntimeException e) {
            log.warn("调用日志写入失败: {}", e.getMessage());
        }
    }
}
