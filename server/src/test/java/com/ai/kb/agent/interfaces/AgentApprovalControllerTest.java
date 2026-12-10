package com.ai.kb.agent.interfaces;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "agent.checkpoint.provider=memory",
        "spring.datasource.url=jdbc:h2:mem:kb_approval_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class AgentApprovalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private void callWriteTool(String threadId) throws Exception {
        mockMvc.perform(post("/api/agent/call")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"" + threadId
                                + "\",\"tool\":\"leave_apply\",\"argsJson\":\"{\\\"days\\\":2,\\\"reason\\\":\\\"病假\\\"}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("PAUSED"));
    }

    @Test
    void writeToolCallPausesAndPendingIsReachable() throws Exception {
        callWriteTool("hitl-1");

        mockMvc.perform(get("/api/agent/pending/hitl-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toolName").value("leave_apply"));
    }

    @Test
    void approveContinuesAndClearsPending() throws Exception {
        callWriteTool("hitl-2");

        mockMvc.perform(post("/api/agent/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"hitl-2\",\"action\":\"approve\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        mockMvc.perform(get("/api/agent/pending/hitl-2"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectDoesNotExecuteAndClearsPending() throws Exception {
        callWriteTool("hitl-3");

        mockMvc.perform(post("/api/agent/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"hitl-3\",\"action\":\"reject\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("REJECTED"));

        mockMvc.perform(get("/api/agent/pending/hitl-3"))
                .andExpect(status().isNotFound());
    }

    @Test
    void missingPendingReturns404() throws Exception {
        mockMvc.perform(get("/api/agent/pending/no-pending"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidActionReturns400() throws Exception {
        callWriteTool("hitl-4");

        mockMvc.perform(post("/api/agent/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"hitl-4\",\"action\":\"maybe\"}"))
                .andExpect(status().isBadRequest());
    }
}
