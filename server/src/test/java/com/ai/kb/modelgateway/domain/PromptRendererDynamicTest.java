package com.ai.kb.modelgateway.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptRendererDynamicTest {

    private final PromptRenderer renderer = new PromptRenderer();

    @Test
    void injectedSpecChangesSystemSection() {
        PromptSpec spec = new PromptSpec("客服角色", "客服任务", "客服片段", "客服格式");
        LlmRequest request = renderer.render(spec, "怎么报销？", "话术内容");

        assertTrue(request.system().contains("客服角色"));
        assertTrue(request.system().contains("客服格式"));
        assertTrue(request.user().contains("客服片段"));
        assertTrue(request.user().contains("怎么报销？"));
    }

    @Test
    void legacyRenderKeepsDefault() {
        LlmRequest request = renderer.render("问题", "内容");
        assertTrue(request.system().contains("企业知识库助手"));
    }
}
