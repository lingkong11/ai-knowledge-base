package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class JwtAuthenticationFilterTest {

    private static final byte[] SECRET = Base64.getEncoder().encodeToString(
            "kb-identity-test-secret-at-least-32-bytes-long".getBytes(StandardCharsets.UTF_8))
            .getBytes(StandardCharsets.UTF_8);

    private final JwtTokenIssuer issuer = new JwtTokenIssuer(SECRET, 7200000L);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(issuer);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validTokenPopulatesPrincipal() throws Exception {
        String token = issuer.issue(new AuthPrincipal("u1", "t1", "admin", TenantRole.ADMIN));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/search");
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertEquals("u1", ((AuthPrincipal) SecurityContextHolder.getContext()
                .getAuthentication().getPrincipal()).userId());
    }

    @Test
    void invalidTokenReturns401AndDoesNotContinue() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/search");
        request.addHeader("Authorization", "Bearer not-a-jwt");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertNull(chain.getRequest());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void healthPathSkipsFilter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertFalse(chain.getRequest() == null);
    }

    @Test
    void filterRunsOnAsyncDispatch() {
        assertFalse(filter.shouldNotFilterAsyncDispatch());
    }
}
