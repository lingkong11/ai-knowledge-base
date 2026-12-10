package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.BrakeReason;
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
        if (!brake.allow(toolName, argsJson)) {
            return ReActCallResult.stopped(brake.lastReason());
        }
        ToolCallResult result = toolCalls.call(toolName, argumentParser.apply(toolName, argsJson));
        if (!result.ok()) {
            return new ReActCallResult(false, result.error(), BrakeReason.NONE);
        }
        return new ReActCallResult(true, result.content(), BrakeReason.NONE);
    }

    public void recordTokens(long tokens) {
        brake.recordTokens(tokens);
    }
}
