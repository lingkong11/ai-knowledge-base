package com.ai.kb.controller;

import com.ai.kb.ai.LlmClient;
import com.ai.kb.config.SecurityConfig;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** HTTP 契约：非流式聊天端点、参数校验、登录权限。 */
@WebMvcTest(controllers = TestModelController.class)
@Import(SecurityConfig.class)
class TestModelControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LlmClient llmClient;

    @MockitoBean
    private JwtUtils jwtUtils;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    @WithMockUser(roles = "USER")
    void chatReturnsAnswerProviderModel() throws Exception {
        when(llmClient.chat("你好")).thenReturn("你好！我是 AI 助手");
        when(llmClient.provider()).thenReturn("deepseek");
        when(llmClient.model()).thenReturn("deepseek-chat");

        mockMvc.perform(post("/api/test-model/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"你好\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.answer").value("你好！我是 AI 助手"))
                .andExpect(jsonPath("$.data.provider").value("deepseek"))
                .andExpect(jsonPath("$.data.model").value("deepseek-chat"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void blankPromptIsRejected() throws Exception {
        mockMvc.perform(post("/api/test-model/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "USER")
    void tooLongPromptIsRejected() throws Exception {
        String longPrompt = "a".repeat(4001);
        mockMvc.perform(post("/api/test-model/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"" + longPrompt + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousIsRejected() throws Exception {
        mockMvc.perform(post("/api/test-model/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"hi\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "USER")
    void upstreamErrorReturns502Code() throws Exception {
        when(llmClient.chat(anyString())).thenThrow(new IllegalStateException("boom"));

        mockMvc.perform(post("/api/test-model/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"prompt\":\"hi\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(502))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("模型调用失败")));
    }
}
