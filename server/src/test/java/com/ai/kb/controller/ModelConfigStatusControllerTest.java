package com.ai.kb.controller;

import com.ai.kb.config.SecurityConfig;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.service.ModelConfigService;
import com.ai.kb.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** HTTP 层契约：普通用户可读状态端点、ADMIN 端点权限不回退。 */
@WebMvcTest(controllers = {ModelConfigStatusController.class, ModelConfigController.class})
@Import(SecurityConfig.class)
class ModelConfigStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ModelConfigService configService;

    @MockitoBean
    private JwtUtils jwtUtils;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCanReadStatus() throws Exception {
        when(configService.toStatusVo(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Map.of("llmProvider", "deepseek", "llmKeyConfigured", true, "demoMode", false));
        when(configService.current()).thenReturn(new com.ai.kb.entity.ModelConfig());

        mockMvc.perform(get("/api/model-config/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.llmProvider").value("deepseek"))
                .andExpect(jsonPath("$.data.llmKeyConfigured").value(true))
                .andExpect(jsonPath("$.data.demoMode").value(false))
                .andExpect(jsonPath("$.data.llmApiUrl").doesNotExist())
                .andExpect(jsonPath("$.data.llmApiKeyMasked").doesNotExist());
    }

    @Test
    void anonymousCannotReadStatus() throws Exception {
        mockMvc.perform(get("/api/model-config/status"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserStillForbiddenOnAdminConfig() throws Exception {
        mockMvc.perform(get("/api/admin/model-config"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReadStatus() throws Exception {
        when(configService.current()).thenReturn(new com.ai.kb.entity.ModelConfig());
        when(configService.toStatusVo(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Map.of("llmProvider", "mock", "llmKeyConfigured", false, "demoMode", true));

        mockMvc.perform(get("/api/model-config/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.demoMode").value(true));
    }
}
