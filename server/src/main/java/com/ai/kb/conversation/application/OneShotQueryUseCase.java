package com.ai.kb.conversation.application;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.agent.application.ReActCallResult;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.retrieval.domain.FilterSpec;

/**
 * 一问一办编排：先带来源回答制度问题，再以同一 threadId 调用写工具提交申请。
 * 写工具返回 PAUSED 时由调用方走审批续跑，本用例不伪装成已提交成功。
 */
public class OneShotQueryUseCase {

    private final RagQueryUseCase rag;
    private final AgentSessionUseCase sessions;
    private final String writeTool;
    private final String writeArgsJson;

    public OneShotQueryUseCase(RagQueryUseCase rag, AgentSessionUseCase sessions,
                               String writeTool, String writeArgsJson) {
        this.rag = rag;
        this.sessions = sessions;
        this.writeTool = writeTool;
        this.writeArgsJson = writeArgsJson;
    }

    public OneShotResult run(FilterSpec spec, String question, String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        RagAnswer answer = rag.answer(spec, question);
        ReActCallResult agentResult = sessions.call(threadId, writeTool, writeArgsJson);
        return new OneShotResult(answer, threadId, writeTool,
                agentResult.content(), agentResult.reason().name());
    }
}
