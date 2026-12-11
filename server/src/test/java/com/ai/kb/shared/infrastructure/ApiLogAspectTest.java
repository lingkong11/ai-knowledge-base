package com.ai.kb.shared.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.CallNode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiLogAspectTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private void authenticate() {
        AuthPrincipal principal = new AuthPrincipal("u-1", "t-1", "alice", TenantRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @Test
    void recordsHttpInterfaceLogOnSuccess() throws Throwable {
        CallLogger logger = mock(CallLogger.class);
        ApiLogAspect aspect = new ApiLogAspect(logger, () -> null);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        when(jp.proceed()).thenReturn("ok");
        authenticate();

        Object result = aspect.around(jp);

        assertEquals("ok", result);
        verify(logger).record(eq(CallNode.HTTP), eq("INTERNAL"), eq("INTERNAL"),
                anyLong(), eq(true), eq(null));
    }

    @Test
    void recordsErrorAndRethrows() throws Throwable {
        CallLogger logger = mock(CallLogger.class);
        ApiLogAspect aspect = new ApiLogAspect(logger, () -> null);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        RuntimeException boom = new RuntimeException("boom");
        when(jp.proceed()).thenThrow(boom);
        authenticate();

        RuntimeException thrown = assertThrows(RuntimeException.class, () -> aspect.around(jp));

        assertSame(boom, thrown);
        verify(logger).record(eq(CallNode.HTTP), eq("INTERNAL"), eq("INTERNAL"),
                anyLong(), eq(false), eq(boom));
    }

    @Test
    void writesAndClearsMdc() throws Throwable {
        CallLogger logger = mock(CallLogger.class);
        ApiLogAspect aspect = new ApiLogAspect(logger, () -> null);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        authenticate();
        when(jp.proceed()).thenAnswer(inv -> {
            assertEquals("t-1", MDC.get(BusinessConstants.MDC_TENANT_ID));
            assertEquals("alice", MDC.get(BusinessConstants.MDC_USER_ID));
            return "ok";
        });

        aspect.around(jp);

        assertNull(MDC.get(BusinessConstants.MDC_TENANT_ID));
        assertNull(MDC.get(BusinessConstants.MDC_USER_ID));
    }

    @Test
    void usesRequestMethodAndUriWhenAvailable() throws Throwable {
        CallLogger logger = mock(CallLogger.class);
        ApiLogAspect.RequestInfo info = new ApiLogAspect.RequestInfo("POST", "/api/knowledge-bases");
        ApiLogAspect aspect = new ApiLogAspect(logger, () -> info);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        when(jp.proceed()).thenReturn("ok");
        authenticate();

        aspect.around(jp);

        verify(logger).record(eq(CallNode.HTTP), eq("POST"), eq("/api/knowledge-bases"),
                anyLong(), eq(true), eq(null));
    }

    @Test
    void skipsExceptionHandlerToAvoidDuplicateLog() throws Exception {
        ProceedingJoinPoint handlerJp = joinPointFor(DummyController.class.getMethod("handleError"));
        ProceedingJoinPoint endpointJp = joinPointFor(DummyController.class.getMethod("normalEndpoint"));

        // 异常处理器被切面二次进入时不能再记一条 OK，否则一次请求出现 ERROR+OK 两条
        org.junit.jupiter.api.Assertions.assertFalse(ApiLogAspect.shouldLog(handlerJp));
        org.junit.jupiter.api.Assertions.assertTrue(ApiLogAspect.shouldLog(endpointJp));
    }

    private static ProceedingJoinPoint joinPointFor(java.lang.reflect.Method method) {
        org.aspectj.lang.reflect.MethodSignature sig = mock(org.aspectj.lang.reflect.MethodSignature.class);
        when(sig.getMethod()).thenReturn(method);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        when(jp.getSignature()).thenReturn(sig);
        return jp;
    }

    static class DummyController {
        @org.springframework.web.bind.annotation.ExceptionHandler(RuntimeException.class)
        public void handleError() {
        }

        public void normalEndpoint() {
        }
    }

    @Test
    void doesNotLeakSensitiveArguments() throws Throwable {
        CallLogger logger = mock(CallLogger.class);
        ApiLogAspect aspect = new ApiLogAspect(logger, () -> null);
        ProceedingJoinPoint jp = mock(ProceedingJoinPoint.class);
        when(jp.getArgs()).thenReturn(new Object[]{"password=secret", "token=abc"});
        when(jp.proceed()).thenReturn("ok");
        authenticate();

        aspect.around(jp);

        // 敏感信息不入库的前提：切面不得读取 joinPoint args（password/token/文件内容都在其中）
        verify(logger).record(eq(CallNode.HTTP), anyString(), anyString(),
                anyLong(), anyBoolean(), eq(null));
        org.mockito.Mockito.verify(jp, org.mockito.Mockito.never()).getArgs();
    }
}
