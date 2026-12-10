package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.AgentStepRecord;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.ToolCallKey;
import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.TripleBrake;

import java.util.function.BiFunction;

/**
 * ReAct 执行入口：每次工具调用先过三重刹车，通过后才交给 ToolCallUseCase。
 * 参数对象由外部解析器提供，应用层不依赖具体工具的 DTO。
 */
public class ReActUseCase {

    private final ToolCallUseCase toolCalls;
    private final TripleBrake brake;
    private final BiFunction<String, String, Object> argumentParser;

    public ReActUseCase(ToolCallUseCase toolCalls, TripleBrake brake,
                        BiFunction<String, String, Object> argumentParser) {
        this.toolCalls = toolCalls;
        this.brake = brake;
        this.argumentParser = argumentParser;
    }

    public ReActCallResult call(String toolName, String argsJson) {
        ReActCallResult result;
        if (!brake.allow(toolName, argsJson)) {
            result = ReActCallResult.stopped(brake.lastReason());
        } else {
            ToolCallResult toolResult = toolCalls.call(toolName, argumentParser.apply(toolName, argsJson));
            if (!toolResult.ok()) {
                result = new ReActCallResult(false, toolResult.error(), BrakeReason.NONE);
            } else {
                result = new ReActCallResult(true, toolResult.content(), BrakeReason.NONE);
            }
        }
        brake.recordStep(new AgentStepRecord(
                brake.stepCount() + 1,
                "agent",
                toolName,
                ToolCallKey.of(toolName, argsJson).argsHash(),
                result.content(),
                result.reason().name()));
        return result;
    }

    public void recordTokens(long tokens) {
        brake.recordTokens(tokens);
    }

    public AgentRunState snapshot(String nextNode) {
        return brake.snapshot(nextNode);
    }

    public void restore(AgentRunState state) {
        brake.restore(state);
    }
}
