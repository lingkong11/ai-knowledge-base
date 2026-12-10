package com.ai.kb.agent.application;

import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.ApprovalDecision;
import com.ai.kb.agent.domain.ApprovalPolicy;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.PendingApproval;

import java.util.Optional;
import java.util.UUID;

/**
 * 按 threadId 恢复会话、执行一步并落盘。每次调用都生成新的 checkpointId，
 * 旧 checkpoint 保留在 saver 中形成可审计历史。
 * 写工具经 ApprovalPolicy 判定为 REVIEW 时进入 pause：不执行工具，落盘 pending 等待审批。
 */
public class AgentSessionUseCase {

    static final String APPROVAL_NODE = "approval:pending";

    private final CheckpointPort checkpoints;
    private final ReActUseCase reAct;
    private final ApprovalPolicy approvalPolicy;

    public AgentSessionUseCase(CheckpointPort checkpoints, ReActUseCase reAct) {
        this(checkpoints, reAct, toolName -> ApprovalDecision.ALLOW);
    }

    public AgentSessionUseCase(CheckpointPort checkpoints, ReActUseCase reAct,
                               ApprovalPolicy approvalPolicy) {
        this.checkpoints = checkpoints;
        this.reAct = reAct;
        this.approvalPolicy = approvalPolicy;
    }

    public ReActCallResult call(String threadId, String toolName, String argsJson) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        if (toolName == null || toolName.isBlank()) {
            throw new IllegalArgumentException("toolName 不能为空");
        }
        AgentCheckpoint saved = checkpoints.load(threadId).orElseGet(() -> AgentCheckpoint.empty(threadId));
        if (saved.state().pending().isPresent()) {
            throw new IllegalArgumentException("该 threadId 有待审批项，请先 approve/reject");
        }
        if (approvalPolicy.decide(toolName) == ApprovalDecision.REVIEW) {
            return pause(threadId, toolName, argsJson, saved);
        }
        reAct.restore(saved.state());
        ReActCallResult result = reAct.call(toolName, argsJson);
        AgentRunState nextState = reAct.snapshot("agent");
        checkpoints.save(new AgentCheckpoint(threadId, UUID.randomUUID().toString(), nextState));
        return result;
    }

    private ReActCallResult pause(String threadId, String toolName, String argsJson,
                                  AgentCheckpoint saved) {
        PendingApproval pending = new PendingApproval(threadId, toolName, argsJson);
        AgentRunState pausedState = new AgentRunState(
                saved.state().steps(),
                saved.state().usedTokens(),
                saved.state().seenCalls(),
                APPROVAL_NODE,
                pending);
        checkpoints.save(new AgentCheckpoint(threadId, UUID.randomUUID().toString(), pausedState));
        return new ReActCallResult(false, "等待人工审批: " + toolName, BrakeReason.PAUSED);
    }

    public Optional<AgentCheckpoint> recover(String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        return checkpoints.load(threadId);
    }
}
