package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.PendingApproval;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata;
import com.alibaba.cloud.ai.graph.action.InterruptionMetadata.ToolFeedback;

import java.util.Objects;

/**
 * 把 HITL 审批状态映射为 Graph Core 的 RunnableConfig，证明 nextNode / resume /
 * addHumanFeedback 的真实接线。本类只构造配置对象，不触发 Graph 执行。
 */
public class GraphResumeConfigFactory {

    private final String approvalNode;

    public GraphResumeConfigFactory(String approvalNode) {
        Objects.requireNonNull(approvalNode, "approvalNode 不能为空");
        if (approvalNode.isBlank()) {
            throw new IllegalArgumentException("approvalNode 不能为空白");
        }
        this.approvalNode = approvalNode;
    }

    public RunnableConfig pauseConfig(String threadId, String checkpointId) {
        return RunnableConfig.builder()
                .threadId(threadId)
                .checkPointId(checkpointId)
                .nextNode(approvalNode)
                .build();
    }

    public RunnableConfig approveConfig(String threadId, String checkpointId, PendingApproval approval) {
        InterruptionMetadata feedback = feedback(approval, ToolFeedback.FeedbackResult.APPROVED, "已批准");
        return RunnableConfig.builder(pauseConfig(threadId, checkpointId))
                .resume()
                .addHumanFeedback(feedback)
                .build();
    }

    public RunnableConfig rejectConfig(String threadId, String checkpointId, PendingApproval approval,
                                       String reason) {
        InterruptionMetadata feedback = feedback(approval, ToolFeedback.FeedbackResult.REJECTED, reason);
        return RunnableConfig.builder(pauseConfig(threadId, checkpointId))
                .resume()
                .addHumanFeedback(feedback)
                .build();
    }

    private InterruptionMetadata feedback(PendingApproval approval,
                                          ToolFeedback.FeedbackResult result, String response) {
        ToolFeedback toolFeedback = ToolFeedback.builder()
                .id(approval.toolName())
                .name(approval.toolName())
                .arguments(approval.argsJson())
                .result(result)
                .response(response)
                .description("HITL 审批反馈")
                .build();
        return InterruptionMetadata.builder()
                .nodeId(approvalNode)
                .addToolFeedback(toolFeedback)
                .build();
    }
}
