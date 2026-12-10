package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.shared.domain.BusinessConstants;
import jakarta.validation.constraints.NotBlank;

/**
 * 只读工具。本 change 只演示工具闭环，返回查询词回执；
 * 接真实检索属 KB-AI-004 之后的 RAG 编排，不在此处引入跨上下文依赖。
 */
public class KbSearchTool implements ToolPort {

    public record KbSearchArgs(@NotBlank String query) {
    }

    @Override
    public String name() {
        return BusinessConstants.TOOL_KB_SEARCH;
    }

    @Override
    public String description() {
        return "按关键词查询知识库制度";
    }

    @Override
    public Class<?> argumentType() {
        return KbSearchArgs.class;
    }

    @Override
    public ToolCallResult execute(Object args) {
        KbSearchArgs typed = (KbSearchArgs) args;
        return new ToolCallResult(true, "已接收查询: " + typed.query(), "");
    }
}
