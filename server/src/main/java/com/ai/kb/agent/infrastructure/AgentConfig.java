package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.application.ToolCallUseCase;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class AgentConfig {

    @Bean
    public ToolRegistry toolRegistry(List<ToolPort> tools) {
        return new ToolRegistry(tools);
    }

    @Bean
    public ToolCallUseCase toolCallUseCase(ToolRegistry registry) {
        return new ToolCallUseCase(registry);
    }

    @Bean
    public ToolPort kbSearchTool() {
        return new KbSearchTool();
    }

    @Bean
    public ToolPort leaveApplyTool() {
        return new LeaveApplyTool();
    }
}
