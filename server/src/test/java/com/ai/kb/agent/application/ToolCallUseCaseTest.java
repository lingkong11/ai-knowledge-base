package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.agent.infrastructure.KbSearchTool;
import com.ai.kb.agent.infrastructure.LeaveApplyTool;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolCallUseCaseTest {

    @Test
    void readAndWriteToolsBothExecuteThroughRegistry() {
        ToolRegistry registry = new ToolRegistry(List.of(new KbSearchTool(), new LeaveApplyTool()));
        ToolCallUseCase useCase = new ToolCallUseCase(registry);

        ToolCallResult read = useCase.call("kb_search", new KbSearchTool.KbSearchArgs("差旅标准"));
        ToolCallResult write = useCase.call("leave_apply", new LeaveApplyTool.LeaveApplyArgs(3, "年假"));

        assertTrue(read.ok());
        assertTrue(write.ok());
        assertEquals(2, registry.registeredNames().size());
    }

    @Test
    void writeToolRejectsOutOfRangeDays() {
        ToolRegistry registry = new ToolRegistry(List.of(new LeaveApplyTool()));
        ToolCallUseCase useCase = new ToolCallUseCase(registry);

        ToolCallResult result = useCase.call("leave_apply", new LeaveApplyTool.LeaveApplyArgs(31, "年假"));

        assertFalse(result.ok());
        assertTrue(result.error().contains("days"));
    }

    @Test
    void resultCarriesContentForModelBackfill() {
        ToolRegistry registry = new ToolRegistry(List.of(new KbSearchTool()));
        ToolCallUseCase useCase = new ToolCallUseCase(registry);

        ToolCallResult result = useCase.call("kb_search", new KbSearchTool.KbSearchArgs("差旅标准"));

        assertTrue(result.ok());
        assertTrue(result.content() != null && !result.content().isBlank(),
                "结果需有正文才能回填给模型");
    }
}
