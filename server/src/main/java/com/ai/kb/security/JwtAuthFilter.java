package com.ai.kb.security;

import com.ai.kb.entity.User;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.utils.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.UUID;

/**
 * JWT 认证过滤器
 * 
 * 工作原理（每个请求都会经过）：
 * 1. 从请求头 Authorization: Bearer <token> 提取 Token
 * 2. 验证 Token 有效性和类型（必须是 Access Token）
 * 3. 从 Token 中提取用户ID，查询数据库获取用户信息
 * 4. 构建 Authentication 对象存入 SecurityContext
 * 5. 后续 Controller 可通过 @AuthenticationPrincipal 获取用户信息
 * 
 * 注意：
 * - 若 Token 无效/过期/缺失 → 请求继续，但不设置 Authentication（会被 SecurityConfig 拦截）
 * - Refresh Token 不用于认证，仅用于换发新 Access Token
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    /** 请求头中的 Token 前缀 */
    private static final String AUTHORIZATION_HEADER = "Authorization";
    /** Bearer 认证类型 */
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtils jwtUtils;
    private final UserRepository userRepository;

    /**
     * SSE（SseEmitter）完成后容器会触发 ASYNC dispatch，请求重新进入安全过滤器链。
     * OncePerRequestFilter 默认跳过 ASYNC 分发，导致 SecurityContext 为空，
     * AuthorizationFilter 判定匿名访问抛 AccessDeniedException；此时 SSE 响应已 committed，
     * 无法回写 403，最终抛出 "response is already committed"。
     * 覆盖此方法让 JWT 认证在 ASYNC dispatch 时重新执行。
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        // 1. 从请求头提取 Token
        String token = extractTokenFromRequest(request);
        if (token == null) {
            // 无 Token，直接放行（后续 SecurityConfig 判断是否需要认证）
            filterChain.doFilter(request, response);
            return;
        }

        // 2. 验证 Token 类型（拒绝 Refresh Token 用于认证）
        if (jwtUtils.isRefreshToken(token)) {
            log.debug("[JWT Filter] 收到Refresh Token，拒绝用于认证，请求: {}", request.getRequestURI());
            filterChain.doFilter(request, response);
            return;
        }

        // 3. 验证 Token 有效性
        if (!jwtUtils.validateToken(token)) {
            log.debug("[JWT Filter] Token无效，请求: {}", request.getRequestURI());
            filterChain.doFilter(request, response);
            return;
        }

        // 4. 从 Token 提取用户ID并查询数据库
        UUID userId = jwtUtils.getUserIdFromToken(token);
        if (userId == null) {
            filterChain.doFilter(request, response);
            return;
        }

        // 5. 验证用户存在且未被禁用
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.debug("[JWT Filter] 用户不存在，userId: {}", userId);
            filterChain.doFilter(request, response);
            return;
        }

        if (user.getStatus() == User.Status.DISABLED) {
            log.debug("[JWT Filter] 用户已禁用，userId: {}", userId);
            filterChain.doFilter(request, response);
            return;
        }

        // 6. 构建 Authentication 并存入 SecurityContext
        String role = jwtUtils.getRoleFromToken(token);
        SimpleGrantedAuthority authority = new SimpleGrantedAuthority("ROLE_" + role);

        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        user,                          // Principal：用户对象
                        null,                          // Credentials：不暴露密码
                        Collections.singletonList(authority) // Authorities：角色
                );

        authentication.setDetails(
                new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContextHolder.getContext().setAuthentication(authentication);

        log.debug("[JWT Filter] 认证成功，用户: {}，角色: {}，请求: {}",
                user.getUsername(), role, request.getRequestURI());

        // 7. 继续过滤器链
        filterChain.doFilter(request, response);
    }

    /**
     * 从 HTTP 请求头中提取 JWT Token
     *
     * @param request HTTP 请求
     * @return Token 字符串，若不存在则返回 null
     */
    private String extractTokenFromRequest(HttpServletRequest request) {
        // 优先从 Authorization 头获取
        String authHeader = request.getHeader(AUTHORIZATION_HEADER);
        if (StringUtils.hasText(authHeader) && authHeader.startsWith(BEARER_PREFIX)) {
            return authHeader.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }
}
