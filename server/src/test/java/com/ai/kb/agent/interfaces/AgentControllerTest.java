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
        "spring.datasource.url=jdbc:h2:mem:kb_agent;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureMockMvc
class AgentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void callThenCheckpointAreReachable() throws Exception {
        mockMvc.perform(post("/api/agent/call")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"threadId\":\"api-thread\",\"tool\":\"kb_search\",\"argsJson\":\"{\\\"query\\\":\\\"x\\\"}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        mockMvc.perform(get("/api/agent/checkpoint/api-thread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.threadId").value("api-thread"))
                .andExpect(jsonPath("$.checkpointId").isNotEmpty());
    }

    @Test
    void missingCheckpointReturns404() throws Exception {
        mockMvc.perform(get("/api/agent/checkpoint/not-exists"))
                .andExpect(status().isNotFound());
    }
}
