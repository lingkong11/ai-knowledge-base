package com.ai.kb.modelgateway.domain;

/**
 * 四段式模板。Context 属于不可信数据，渲染时与用户问题一起进入 user 段。
 */
public record PromptSpec(String role, String task, String context, String format) {

    public static PromptSpec knowledgeBase() {
        return new PromptSpec(
                "你是企业知识库助手，只依据给定上下文与制度知识作答。",
                "回答用户关于制度、流程与报销标准的问题。",
                "检索到的制度片段",
                "用简洁要点作答；依据不足时明确说明不确定，不得编造。");
    }
}
