package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.agent.application.ApprovalUseCase;
import com.ai.kb.agent.application.ReActUseCase;
import com.ai.kb.agent.application.ToolCallUseCase;
import com.ai.kb.agent.domain.AgentBudget;
import com.ai.kb.agent.domain.ApprovalPolicy;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.agent.domain.TripleBrake;
import com.ai.kb.agent.domain.WriteToolApprovalPolicy;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.BusinessConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration
public class AgentConfig {

    @Bean
    public ToolRegistry toolRegistry(List<ToolPort> tools) {
        return new ToolRegistry(tools);
    }

    @Bean
    public ToolCallUseCase toolCallUseCase(ToolRegistry registry, CallLogger callLogger) {
        return new ToolCallUseCase(registry, callLogger);
    }

    @Bean
    public ToolPort kbSearchTool() {
        return new KbSearchTool();
    }

    @Bean
    public ToolPort leaveApplyTool() {
        return new LeaveApplyTool();
    }

    @Bean
    public AgentBudget agentBudget(
            @Value("${agent.max-rounds:8}") int maxRounds,
            @Value("${agent.token-budget:12000}") int tokenBudget,
            @Value("${agent.tool.circuit-threshold:3}") int circuitThreshold) {
        return new AgentBudget(maxRounds, tokenBudget, circuitThreshold);
    }

    @Bean
    public TripleBrake tripleBrake(AgentBudget budget) {
        return new TripleBrake(budget);
    }

    @Bean
    public ToolArgumentParser toolArgumentParser() {
        return new ToolArgumentParser(Map.of(
                BusinessConstants.TOOL_KB_SEARCH, KbSearchTool.KbSearchArgs.class,
                BusinessConstants.TOOL_LEAVE_APPLY, LeaveApplyTool.LeaveApplyArgs.class));
    }

    @Bean
    public ReActUseCase reActUseCase(ToolCallUseCase toolCalls, TripleBrake brake,
                                     ToolArgumentParser parser) {
        return new ReActUseCase(toolCalls, brake, parser);
    }

    @Bean
    public ApprovalPolicy approvalPolicy() {
        return new WriteToolApprovalPolicy(Set.of(BusinessConstants.TOOL_LEAVE_APPLY));
    }

    @Bean
    public AgentSessionUseCase agentSessionUseCase(CheckpointPort checkpoints, ReActUseCase reAct,
                                                   ApprovalPolicy approvalPolicy) {
        return new AgentSessionUseCase(checkpoints, reAct, approvalPolicy);
    }

    @Bean
    public ApprovalUseCase approvalUseCase(CheckpointPort checkpoints, ReActUseCase reAct) {
        return new ApprovalUseCase(checkpoints, reAct);
    }

    @Bean
    public GraphResumeConfigFactory graphResumeConfigFactory() {
        return new GraphResumeConfigFactory("approval");
    }
}
