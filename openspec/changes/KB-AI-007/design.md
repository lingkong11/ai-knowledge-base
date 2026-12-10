# KB-AI-007 方案

## 模块边界

```text
agent.domain        ApprovalDecision / ApprovalPolicy / PendingApproval（JDK-only）
agent.application   ApprovalUseCase（审批编排）/ AgentSessionUseCase（pause 分支）
agent.infrastructure GraphResumeConfigFactory（Graph Core RunnableConfig 适配）
agent.interfaces    AgentController（增 approve / pending 端点）/ 审批 DTO
```

domain 只用 JDK 类型；Graph Core 的 `RunnableConfig` / `InterruptionMetadata` 只出现在 infrastructure。application 不感知 Graph 类型，通过 `ApprovalUseCase` 返回领域结果；`GraphResumeConfigFactory` 供 infrastructure/测试调用以证明 nextNode/withResume 接线。

## 审批边界（读自治、写审批）

- `ApprovalPolicy` 持有一份"需审批工具名"集合（默认 `leave_apply`），判定返回 `ApprovalDecision`（ALLOW / REVIEW）。
- `AgentSessionUseCase.call` 在调用 `reAct.call` 前先查策略：ALLOW 走原链路；REVIEW 则构造 `PendingApproval(threadId, toolName, argsJson)`，写入 checkpoint 的 `nextNode=approval:pending`，返回 pause 结果，不触发工具执行、不消耗预算。
- 用 `nextNode` 字符串承载 pending 的轻量标记，避免改 KB-AI-005 已冻结的 `AgentRunState` 记录结构；真正的工具参数由 `PendingApproval` 记录携带并随 checkpoint 一起落盘。

## 状态与时序

```text
call(写工具) → policy=REVIEW → save(checkpoint, nextNode="approval:pending", pending) → PAUSED
approve(threadId) → load → 取 pending → reAct.call(原工具) → save(nextNode="agent", pending 清空) → OK
reject(threadId)  → load → 取 pending → 不执行工具 → save(nextNode="agent", pending 清空, reason=REJECTED) → REJECTED
```

- 未知 threadId 或无 pending 的 approve/reject：抛 `IllegalArgumentException`（领域层），控制器映射 404。
- 拒绝不产生副作用：不调用 `ToolPort.execute`，token/步数不增加；原因回填到 `ReActCallResult.reason`。

## Graph 恢复配置（nextNode / withResume 接线）

- `GraphResumeConfigFactory.pauseConfig(threadId, checkpointId)` → `RunnableConfig.builder().threadId(...).checkPointId(...).nextNode("approval").build()`。
- `GraphResumeConfigFactory.approveConfig(...)` → 以 pauseConfig 为基底，`.resume()` + `.addHumanFeedback(InterruptionMetadata.builder().nodeId("approval").addToolFeedback(ToolFeedback builder result=APPROVED).build())`。
- `GraphResumeConfigFactory.rejectConfig(...)` → 同 approve，但 `FeedbackResult=REJECTED`。
- 断言维度：`config.nextNode()=Optional.of("approval")`、`InterruptData` 含反馈、`threadId/checkPointId` 透传；不启动 Graph 执行（无模型 key）。

## 测试策略

- T1 红灯：`ApprovalPolicyTest`（读写工具判定）、`AgentSessionPauseTest`（写工具不执行 + nextNode 标记 + 落盘）。
- T2 红灯：`ApprovalUseCaseTest`（批准续跑 / 拒绝无副作用 / 无 pending 抛错）、`GraphResumeConfigFactoryTest`（nextNode/resume/humanFeedback 真实对象断言）、`AgentApprovalControllerTest`（端点 + 404）。
- 绿灯后跑全量 `mvn -f server/pom.xml -q test`，记录 exit code。

## 风险与回滚

- 风险：Graph Core 的 `InterruptionMetadata.Builder` 需要 `nodeId`/`state` 才 build；测试以真实对象构造，若缺字段红灯暴露，按 javap 签名补齐，不 mock。
- 风险：`ToolFeedback` 构造器参数较多，用 builder 并只设 id/name/result；字段以 javap 为准。
- 回滚：保留 `feat/KB-AI-007`；合并后执行 `git revert -m 1 <merge>`；checkpoint 表保留不删。
