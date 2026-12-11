package com.ai.kb.conversation.interfaces;

import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.conversation.domain.SourceRef;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_conversation_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class ConversationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RagQueryUseCase ragQueryUseCase;

    private void stubRag() {
        when(ragQueryUseCase.answer(any(), anyString())).thenReturn(new RagAnswer(
                "制度：请假 2 天", List.of(new SourceRef("c1", "d1", "请假制度", 0.9, "vector")),
                10, 5, 15));
    }

    @Test
    void queryReturnsAnswerWithSources() throws Exception {
        stubRag();

        mockMvc.perform(post("/api/conversation/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"question\":\"请假制度？\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("制度：请假 2 天"))
                .andExpect(jsonPath("$.sources[0].chunkId").value("c1"))
                .andExpect(jsonPath("$.totalTokens").value(15));
    }

    @Test
    void oneShotPausesAndPendingIsReachable() throws Exception {
        stubRag();

        mockMvc.perform(post("/api/conversation/one-shot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"question\":\"请假制度？\",\"threadId\":\"shot-api-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer.answer").value("制度：请假 2 天"))
                .andExpect(jsonPath("$.threadId").value("shot-api-1"))
                .andExpect(jsonPath("$.toolName").value("leave_apply"))
                .andExpect(jsonPath("$.brakeReason").value("PAUSED"));

        mockMvc.perform(get("/api/agent/pending/shot-api-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolName").value("leave_apply"));
    }

    @Test
    void blankQuestionReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/conversation/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"question\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blankThreadIdReturnsBadRequest() throws Exception {
        stubRag();

        mockMvc.perform(post("/api/conversation/one-shot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"t1\",\"question\":\"请假制度？\",\"threadId\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void streamBlankQuestionReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/conversation/stream")
                        .param("question", " ")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parseKbIdsDeduplicatesAndTrims() {
        org.junit.jupiter.api.Assertions.assertEquals(
                java.util.List.of("a", "b"),
                ConversationController.parseKbIds(" a , b ,a, ,"));
        org.junit.jupiter.api.Assertions.assertTrue(ConversationController.parseKbIds("").isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(ConversationController.parseKbIds(null).isEmpty());
    }
}
