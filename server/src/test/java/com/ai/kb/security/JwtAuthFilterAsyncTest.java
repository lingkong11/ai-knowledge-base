package com.ai.kb.security;

import com.ai.kb.entity.User;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.utils.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 复现 SSE 场景的 ASYNC dispatch 认证丢失：
 * OncePerRequestFilter 默认跳过 ASYNC 分发，导致二次进入安全链时
 * SecurityContext 为空 → AccessDeniedException（response 已 committed）。
 */
class JwtAuthFilterAsyncTest {

    private JwtUtils jwtUtils;
    private UserRepository userRepository;
    private JwtAuthFilter filter;

    private final UUID userId = UUID.randomUUID();
    private final String token = "valid-access-token";

    @BeforeEach
    void setUp() {
        jwtUtils = mock(JwtUtils.class);
        userRepository = mock(UserRepository.class);
        filter = new JwtAuthFilter(jwtUtils, userRepository);

        when(jwtUtils.isRefreshToken(token)).thenReturn(false);
        when(jwtUtils.validateToken(token)).thenReturn(true);
        when(jwtUtils.getUserIdFromToken(token)).thenReturn(userId);
        when(jwtUtils.getRoleFromToken(token)).thenReturn("USER");

        User user = new User();
        user.setId(userId);
        user.setUsername("alice");
        user.setStatus(User.Status.ENABLED);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private MockHttpServletRequest request(DispatcherType type) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/chat/stream-query");
        req.setDispatcherType(type);
        req.addHeader("Authorization", "Bearer " + token);
        return req;
    }

    @Test
    void authenticatesOnInitialRequest() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request(DispatcherType.REQUEST), new MockHttpServletResponse(), chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication(),
                "初始请求必须建立认证");
        verify(jwtUtils).validateToken(token);
    }

    @Test
    void authenticatesOnAsyncDispatch() throws Exception {
        // 复现场景：SSE 完成后 ASYNC dispatch 重新进入过滤器链
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request(DispatcherType.ASYNC), new MockHttpServletResponse(), chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication(),
                "ASYNC dispatch（SSE 完成）必须重新建立认证，否则 AccessDeniedException");
        verify(jwtUtils).validateToken(token);
    }

    @Test
    void skipsRefreshTokenOnAsyncDispatch() throws Exception {
        when(jwtUtils.isRefreshToken(token)).thenReturn(true);
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request(DispatcherType.ASYNC), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication(),
                "Refresh Token 不得用于认证");
        verify(jwtUtils, never()).validateToken(anyString());
    }
}
