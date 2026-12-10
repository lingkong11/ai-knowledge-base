package com.ai.kb.agent.domain;

import java.util.Objects;
import java.util.Set;

/** 写工具白名单策略：名单内工具需审批，其余（含未知工具）自治。 */
public class WriteToolApprovalPolicy implements ApprovalPolicy {

    private final Set<String> writeTools;

    public WriteToolApprovalPolicy(Set<String> writeTools) {
        Objects.requireNonNull(writeTools, "writeTools 不能为空");
        this.writeTools = Set.copyOf(writeTools);
    }

    @Override
    public ApprovalDecision decide(String toolName) {
        return writeTools.contains(toolName) ? ApprovalDecision.REVIEW : ApprovalDecision.ALLOW;
    }
}
