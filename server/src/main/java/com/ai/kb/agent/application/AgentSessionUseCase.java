package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.CheckpointPort;

import java.util.Optional;
import java.util.UUID;

/**
 * 按 threadId 恢复会话、执行一步并落盘。每次调用都生成新的 checkpointId，
 * 旧 checkpoint 保留在 saver 中形成可审计历史。
 */
public class AgentSessionUseCase {

    private final CheckpointPort checkpoints;
    private final ReActUseCase reAct;

    public AgentSessionUseCase(CheckpointPort checkpoints, ReActUseCase reAct) {
        this.checkpoints = checkpoints;
        this.reAct = reAct;
    }

    public ReActCallResult call(String threadId, String toolName, String argsJson) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        if (toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("toolName 不能为空");
        }
        AgentCheckpoint saved = checkpoints.load(threadId).orElseGet(() -> AgentCheckpoint.empty(threadId));
        reAct.restore(saved.state());
        ReActCallResult result = reAct.call(toolName, argsJson);
        AgentRunState nextState = reAct.snapshot("agent");
        checkpoints.save(new AgentCheckpoint(threadId, UUID.randomUUID().toString(), nextState));
        return result;
    }

    public Optional<AgentCheckpoint> recover(String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        return checkpoints.load(threadId);
    }
}
