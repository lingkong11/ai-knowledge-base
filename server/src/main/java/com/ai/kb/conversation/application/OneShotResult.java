package com.ai.kb.conversation.application;

import com.ai.kb.conversation.domain.RagAnswer;

/**
 * 一问一办结果：带来源回答 + 提交申请的 threadId 与审批状态。
 */
public record OneShotResult(RagAnswer answer, String threadId, String toolName,
                            String agentAnswer, String brakeReason) {
}
