package com.ai.kb.shared.interfaces;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.shared.domain.TokenUsageLog;
import com.ai.kb.shared.domain.TokenUsageStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-identity-test-secret-at-least-32-bytes-long",
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_token_usage_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password="
})
@AutoConfigureMockMvc
class TokenUsageControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @MockitoBean
    private TokenUsageStore tokenUsageStore;

    private String token(String tenant) {
        return tokenIssuer.issue(new AuthPrincipal("u1", tenant, "admin", TenantRole.ADMIN));
    }

    @Test
    void requiresAuth() throws Exception {
        mockMvc.perform(get("/api/logs/tokens").param("traceId", "trace-1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingTraceIdReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/logs/tokens")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("t1")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsTenantScopedTokenUsage() throws Exception {
        when(tokenUsageStore.findByTraceId("trace-1", "t1")).thenReturn(List.of(
                new TokenUsageLog("trace-1", "t1", "admin", 3, 4, 7,
                        true, "CONTEXT_TRUNCATED", Instant.parse("2026-12-11T10:00:00Z"))));

        mockMvc.perform(get("/api/logs/tokens").param("traceId", "trace-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("t1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].promptTokens").value(3))
                .andExpect(jsonPath("$[0].totalTokens").value(7))
                .andExpect(jsonPath("$[0].degraded").value(true))
                .andExpect(jsonPath("$[0].reason").value("CONTEXT_TRUNCATED"));
    }

    @Test
    void crossTenantReturnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/logs/tokens").param("traceId", "trace-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token("t2")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}
