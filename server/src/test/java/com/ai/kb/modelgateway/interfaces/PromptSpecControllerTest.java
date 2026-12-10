package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.modelgateway.domain.PromptSpecStore;
import com.ai.kb.modelgateway.domain.StoredPromptSpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-identity-test-secret-at-least-32-bytes-long",
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_prompt_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class PromptSpecControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @MockitoBean
    private PromptSpecStore promptSpecStore;

    private String adminToken() {
        return tokenIssuer.issue(new AuthPrincipal("u1", "t1", "admin", TenantRole.ADMIN));
    }

    @Test
    void listsPresets() throws Exception {
        org.mockito.Mockito.when(promptSpecStore.all()).thenReturn(List.of(
                new StoredPromptSpec("KB_ASSISTANT", "默认", "任务", "片段", "格式", "描述")));
        mockMvc.perform(get("/api/prompt-specs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specs[0].code").value("KB_ASSISTANT"));
    }

    @Test
    void selectKnownCodeWritesTenant() throws Exception {
        org.mockito.Mockito.when(promptSpecStore.findByCode("SUPPORT_AGENT"))
                .thenReturn(Optional.of(new StoredPromptSpec("SUPPORT_AGENT", "客服", "任务", "片段", "格式", "描述")));
        mockMvc.perform(put("/api/prompt-specs/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"SUPPORT_AGENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUPPORT_AGENT"));
        verify(promptSpecStore).select("t1", "SUPPORT_AGENT");
    }

    @Test
    void unknownCodeReturnsBadRequest() throws Exception {
        org.mockito.Mockito.when(promptSpecStore.findByCode("GHOST")).thenReturn(Optional.empty());
        mockMvc.perform(put("/api/prompt-specs/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"GHOST\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void memberCannotSelect() throws Exception {
        String member = tokenIssuer.issue(new AuthPrincipal("u2", "t1", "member", TenantRole.MEMBER));
        mockMvc.perform(put("/api/prompt-specs/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + member)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"SUPPORT_AGENT\"}"))
                .andExpect(status().isForbidden());
    }
}
