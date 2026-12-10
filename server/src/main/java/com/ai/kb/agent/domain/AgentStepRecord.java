package com.ai.kb.agent.domain;

/** 一次 Agent 步骤的可审计记录；字段全部为 JDK 类型，便于 checkpoint 序列化。 */
public record AgentStepRecord(int seq, String node, String toolName,
                              String argsHash, String result, String reason) {
}
