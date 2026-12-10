package com.ai.kb.shared.domain;

import com.ai.kb.agent.domain.ApprovalAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 行为不变表征：枚举 name() 必须与既有 HTTP/SQL 字符串值一致。
 */
class DtoValueSnapshotTest {

    @Test
    void callNodeNamesMatchExistingLogValues() {
        assertEquals("HTTP", CallNode.HTTP.name());
        assertEquals("RETRIEVAL", CallNode.RETRIEVAL.name());
        assertEquals("LLM", CallNode.LLM.name());
        assertEquals("TOOL", CallNode.TOOL.name());
    }

    @Test
    void configProviderValuesRemainLowercase() {
        assertEquals("mock", ProviderKind.MOCK.configValue());
        assertEquals("dashscope", ProviderKind.DASHSCOPE.configValue());
        assertEquals("openai", ProviderKind.OPENAI.configValue());
        assertEquals("deepseek", ProviderKind.DEEPSEEK.configValue());
        assertEquals("postgres", CheckpointProviderKind.POSTGRES.configValue());
        assertEquals("memory", CheckpointProviderKind.MEMORY.configValue());
    }

    @Test
    void approvalActionsRemainLowercase() {
        assertEquals("approve", ApprovalAction.APPROVE.value());
        assertEquals("reject", ApprovalAction.REJECT.value());
    }
}
