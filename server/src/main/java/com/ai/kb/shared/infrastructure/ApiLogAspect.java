package com.ai.kb.shared.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.CallNode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * KB-AI-016：接口统一日志切面。
 * 环绕所有 {@code @RestController}，输出 MDC 链路字段、控制台接口日志与异常日志，
 * 并复用 {@link CallLogger} 落 api_call_log。不读取 joinPoint 参数，避免敏感信息入日志。
 */
@Aspect
public class ApiLogAspect {

    private static final Logger log = LoggerFactory.getLogger(ApiLogAspect.class);
    private static final String UNKNOWN = "INTERNAL";

    /** HTTP 请求元数据；非 web 上下文用 UNKNOWN 回退。 */
    public record RequestInfo(String method, String path) {
        public RequestInfo {
            method = method == null || method.isBlank() ? UNKNOWN : method;
            path = path == null || path.isBlank() ? UNKNOWN : path;
        }
    }

    private final CallLogger callLogger;
    private final java.util.function.Supplier<RequestInfo> requestInfoProvider;

    public ApiLogAspect(CallLogger callLogger) {
        this(callLogger, ApiLogAspect::currentRequestInfo);
    }

    /** 包内可见：供测试注入请求元数据，不依赖 web 上下文。 */
    ApiLogAspect(CallLogger callLogger, java.util.function.Supplier<RequestInfo> requestInfoProvider) {
        this.callLogger = callLogger;
        this.requestInfoProvider = requestInfoProvider;
    }

    /**
     * 异常由 Controller 的 @ExceptionHandler 处理后，Spring MVC 会再次进入该类的方法；
     * 若不过滤，同一次请求会记 ERROR + OK 两条。故跳过异常处理器方法。
     */
    static boolean shouldLog(ProceedingJoinPoint joinPoint) {
        if (!(joinPoint.getSignature() instanceof org.aspectj.lang.reflect.MethodSignature signature)) {
            return true;
        }
        java.lang.reflect.Method method = signature.getMethod();
        return method == null || method.getAnnotation(
                org.springframework.web.bind.annotation.ExceptionHandler.class) == null;
    }

    @Around("@within(org.springframework.web.bind.annotation.RestController)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        if (!shouldLog(joinPoint)) {
            return joinPoint.proceed();
        }
        long start = System.currentTimeMillis();
        RequestInfo info = safeRequestInfo();
        String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
        putPrincipalToMdc();
        Throwable failure = null;
        try {
            return joinPoint.proceed();
        } catch (Throwable error) {
            failure = error;
            throw error;
        } finally {
            long durationMs = System.currentTimeMillis() - start;
            boolean success = failure == null;
            if (success) {
                log.info("API method={} path={} status=OK durationMs={} traceId={}",
                        info.method(), info.path(), durationMs, traceId);
            } else {
                log.error("API method={} path={} status=ERROR durationMs={} traceId={} error={}: {}",
                        info.method(), info.path(), durationMs, traceId,
                        failure.getClass().getSimpleName(), failure.getMessage());
            }
            callLogger.record(CallNode.HTTP, info.method(), info.path(), durationMs, success, failure);
            MDC.remove(BusinessConstants.MDC_TENANT_ID);
            MDC.remove(BusinessConstants.MDC_USER_ID);
        }
    }

    private RequestInfo safeRequestInfo() {
        try {
            RequestInfo info = requestInfoProvider.get();
            return info == null ? new RequestInfo(UNKNOWN, UNKNOWN) : info;
        } catch (RuntimeException e) {
            return new RequestInfo(UNKNOWN, UNKNOWN);
        }
    }

    private void putPrincipalToMdc() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            MDC.put(BusinessConstants.MDC_TENANT_ID, principal.tenantId());
            MDC.put(BusinessConstants.MDC_USER_ID, principal.username());
        }
    }

    private static RequestInfo currentRequestInfo() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes servletAttrs) {
            jakarta.servlet.http.HttpServletRequest request = servletAttrs.getRequest();
            return new RequestInfo(request.getMethod(), request.getRequestURI());
        }
        return new RequestInfo(UNKNOWN, UNKNOWN);
    }
}
