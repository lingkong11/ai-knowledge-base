package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.PendingApproval;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * HITL 审批编排：按 threadId 取出 pending，批准则续跑原工具，拒绝则不执行。
 * 两条路径都清空 pending 并落盘，避免同一审批被重复消费。
 */
public class ApprovalUseCase {

    private final CheckpointPort checkpoints;
    private final ReActUseCase reAct;

    public ApprovalUseCase(CheckpointPort checkpoints, ReActUseCase reAct) {
        this.checkpoints = checkpoints;
        this.reAct = reAct;
    }

    public ReActCallResult approve(String threadId) {
        PendingApproval pending = requirePending(threadId);
        AgentCheckpoint saved = checkpoints.load(threadId).orElseThrow();
        reAct.restore(saved.state());
        ReActCallResult result = reAct.call(pending.toolName(), pending.argsJson());
        saveCleared(threadId, saved.state(), result.reason());
        return result;
    }

    public ReActCallResult reject(String threadId) {
        PendingApproval pending = requirePending(threadId);
        AgentCheckpoint saved = checkpoints.load(threadId).orElseThrow();
        saveCleared(threadId, saved.state(), BrakeReason.REJECTED);
        return new ReActCallResult(false, "审批已拒绝: " + pending.toolName(), BrakeReason.REJECTED);
    }

    public Optional<PendingApproval> pending(String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        return checkpoints.load(threadId).flatMap(cp -> cp.state().pending());
    }

    private PendingApproval requirePending(String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        return checkpoints.load(threadId)
                .flatMap(cp -> cp.state().pending())
                .orElseThrow(() -> new IllegalArgumentException("无待审批项: " + threadId));
    }

    private void saveCleared(String threadId, AgentRunState previous, BrakeReason reason) {
        AgentRunState state = new AgentRunState(
                previous.steps(),
                previous.usedTokens(),
                previous.seenCalls(),
                "agent",
                null);
        checkpoints.save(new AgentCheckpoint(threadId, UUID.randomUUID().toString(), state));
    }
}
