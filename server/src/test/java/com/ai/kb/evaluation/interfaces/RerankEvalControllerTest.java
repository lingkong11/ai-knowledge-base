package com.ai.kb.evaluation.interfaces;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "llm.provider=mock",
        "rerank.provider=mock",
        "spring.datasource.url=jdbc:h2:mem:kb_rerank;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "agent.checkpoint.provider=memory"
})
@AutoConfigureMockMvc
class RerankEvalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rerankReportEndpointIsReachable() throws Exception {
        mockMvc.perform(get("/api/eval/rerank-report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datasetVersion").exists())
                .andExpect(jsonPath("$.beforeHitRate").exists())
                .andExpect(jsonPath("$.afterHitRate").exists());
    }
}
