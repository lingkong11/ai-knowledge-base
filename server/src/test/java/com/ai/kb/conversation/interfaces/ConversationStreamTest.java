package com.ai.kb.conversation.interfaces;

import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.retrieval.domain.FilterSpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** KB-AI-017：流式 RAG 端点鉴权与 kbIds 传递（真 JWT principal）。 */
@SpringBootTest(properties = {
        "identity.auth-enabled=true",
        "jwt.secret=kb-stream-test-secret-32-bytes-min",
        "agent.checkpoint.provider=memory",
        "embedding.provider=mock",
        "spring.datasource.url=jdbc:h2:mem:kb_stream_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class ConversationStreamTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TokenIssuer tokenIssuer;
    @MockitoBean
    private RagQueryUseCase ragQueryUseCase;

    private String token(String tenant) {
        return tokenIssuer.issue(new AuthPrincipal("u-" + tenant, tenant, "admin", TenantRole.ADMIN));
    }

    @Test
    void streamPassesParsedKbIdsAndPrincipalTenantToRagSpec() throws Exception {
        ArgumentCaptor<FilterSpec> specCaptor = ArgumentCaptor.forClass(FilterSpec.class);
        when(ragQueryUseCase.stream(any(), anyString(), any())).thenReturn(RagQueryUseCase.StreamResult.none());

        mockMvc.perform(get("/api/conversation/stream")
                        .header("Authorization", "Bearer " + token("t9"))
                        .param("question", "请假制度？")
                        .param("kbIds", "kb-1,kb-2,kb-1")
                        .param("topK", "7")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn()
                .getAsyncResult(5000);

        verify(ragQueryUseCase).stream(specCaptor.capture(), anyString(), any());
        FilterSpec captured = specCaptor.getValue();
        assertEquals(List.of("kb-1", "kb-2"), captured.kbIds(), "kbIds 去重保序");
        assertEquals(7, captured.topK());
        assertEquals("t9", captured.tenantId(), "tenantId 只取 principal，忽略请求参数");
    }

    @Test
    void streamWithoutKbIdsScopesToAllTenantKbs() throws Exception {
        ArgumentCaptor<FilterSpec> specCaptor = ArgumentCaptor.forClass(FilterSpec.class);
        when(ragQueryUseCase.stream(any(), anyString(), any())).thenReturn(RagQueryUseCase.StreamResult.none());

        mockMvc.perform(get("/api/conversation/stream")
                        .header("Authorization", "Bearer " + token("t9"))
                        .param("question", "制度？")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn()
                .getAsyncResult(5000);

        verify(ragQueryUseCase).stream(specCaptor.capture(), anyString(), any());
        assertEquals(List.of(), specCaptor.getValue().kbIds(), "空 kbIds = 不收窄");
    }

    @Test
    void streamWithoutTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/conversation/stream")
                        .param("question", "制度？")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void streamEmitsChunkEventsThroughSink() throws Exception {
        doAnswer(invocation -> {
            com.ai.kb.modelgateway.domain.LlmStreamSink sink = invocation.getArgument(2);
            sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("依据制度：", false));
            sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("500 元", false));
            sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("", true));
            return RagQueryUseCase.StreamResult.none();
        }).when(ragQueryUseCase).stream(any(), anyString(), any());

        mockMvc.perform(get("/api/conversation/stream")
                        .header("Authorization", "Bearer " + token("t9"))
                        .param("question", "差旅标准？")
                        .param("kbIds", "kb-1")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn()
                .getAsyncResult(5000);
    }

    @Test
    void streamFailureCompletesWithError() throws Exception {
        org.mockito.Mockito.doThrow(new IllegalStateException("模型不可用"))
                .when(ragQueryUseCase).stream(any(), anyString(), any());

        mockMvc.perform(get("/api/conversation/stream")
                        .header("Authorization", "Bearer " + token("t9"))
                        .param("question", "制度？")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andReturn()
                .getAsyncResult(5000);
    }

    @Test
    void parseKbIdsSingleAndSpaces() {
        assertEquals(List.of("kb-x"), ConversationController.parseKbIds("  kb-x  "));
        assertEquals(List.of("a", "b", "c"), ConversationController.parseKbIds("a,b,c"));
    }
}
