package com.ai.kb.modelgateway.domain;

/**
 * 骨架阶段的最小 Prompt 渲染器。Day3 的 KB-AI-001 T3 会扩展为四段式模板。
 */
public class PromptRenderer {

    public static final String DEFAULT_SYSTEM =
            "你是企业知识库助手。请简洁、准确地回答用户问题；不确定时明确说明不确定。";

    public LlmRequest render(String question) {
        return new LlmRequest(DEFAULT_SYSTEM, question == null ? "" : question.trim());
    }
}
