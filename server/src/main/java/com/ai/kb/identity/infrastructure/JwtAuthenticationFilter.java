package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.shared.domain.BusinessConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Bearer token 解析。异步分发必须重新执行，避免 SSE 线程丢失 principal。
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final List<String> PUBLIC_PATHS = List.of("/api/health", "/api/auth/login", "/api/auth/register");

    private final TokenIssuer tokenIssuer;
    private final boolean authEnabled;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtAuthenticationFilter(TokenIssuer tokenIssuer) {
        this(tokenIssuer, true);
    }

    public JwtAuthenticationFilter(TokenIssuer tokenIssuer, boolean authEnabled) {
        this.tokenIssuer = tokenIssuer;
        this.authEnabled = authEnabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !authEnabled || PUBLIC_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            writeUnauthorized(response);
            return;
        }
        var principal = tokenIssuer.parse(header.substring(BEARER_PREFIX.length()));
        if (principal.isEmpty()) {
            writeUnauthorized(response);
            return;
        }
        AuthPrincipal auth = principal.get();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(auth, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + auth.role().name()))));
        filterChain.doFilter(request, response);
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Map.of("error", BusinessConstants.ERR_NOT_AUTHENTICATED));
    }
}
