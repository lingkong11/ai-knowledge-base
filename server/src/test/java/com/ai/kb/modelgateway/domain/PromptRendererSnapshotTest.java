package com.ai.kb.modelgateway.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 行为不变表征：段标签与拼接顺序重构前后逐字节一致。
 */
class PromptRendererSnapshotTest {

    @Test
    void renderSnapshotRemainsByteIdentical() {
        PromptSpec spec = new PromptSpec("角色描述", "任务描述", "制度片段", "格式描述");
        LlmRequest request = new PromptRenderer(spec).render("  问题？  ", "  上下文  ");

        assertEquals("【角色】角色描述\n【任务】任务描述\n【格式】格式描述", request.system());
        assertEquals("【制度片段】上下文\n【用户问题】问题？", request.user());
    }

    @Test
    void nullContextStillRendersEmptySection() {
        PromptSpec spec = new PromptSpec("R", "T", "C", "F");
        LlmRequest request = new PromptRenderer(spec).render("Q", null);
        assertEquals("【C】\n【用户问题】Q", request.user());
    }
}
