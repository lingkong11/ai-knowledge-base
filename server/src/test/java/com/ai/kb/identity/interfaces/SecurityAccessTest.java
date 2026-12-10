package com.ai.kb.identity.interfaces;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.retrieval.application.RetrievalUseCase;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-identity-test-secret-at-least-32-bytes-long",
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_security_access;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class SecurityAccessTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @MockitoBean
    private RetrievalUseCase retrievalUseCase;

    private String token() {
        return tokenIssuer.issue(new AuthPrincipal("u1", "t-token", "admin", TenantRole.ADMIN));
    }

    @Test
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/api/health")).andExpect(status().isOk());
    }

    @Test
    void protectedEndpointsRequireToken() throws Exception {
        mockMvc.perform(post("/api/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"queryVector\":\"[0.1]\",\"topK\":1}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/conversation/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"question\":\"x\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/agent/pending/x")).andExpect(status().isUnauthorized());
    }

    @Test
    void requestBodyTenantIgnoredInFavorOfToken() throws Exception {
        when(retrievalUseCase.search(any(), any())).thenReturn(List.of(
                new RetrievedChunk("c1", "d1", "content", 0.9, "vector")));

        mockMvc.perform(post("/api/search")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t-body\",\"queryVector\":\"[0.1]\",\"topK\":1}"))
                .andExpect(status().isOk());

        ArgumentCaptor<FilterSpec> captor = ArgumentCaptor.forClass(FilterSpec.class);
        verify(retrievalUseCase).search(captor.capture(), any());
        assertEquals("t-token", captor.getValue().tenantId());
    }
}
