package com.ai.kb.agent.domain;

/** 审批边界策略。domain 端口，读写判定规则由实现注入。 */
@FunctionalInterface
public interface ApprovalPolicy {
    ApprovalDecision decide(String toolName);
}
