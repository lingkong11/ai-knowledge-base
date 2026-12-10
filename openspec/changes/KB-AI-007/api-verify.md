# API 签名核验（javap 实证）

核验目的：HITL 的 nextNode/withResume 与审批 API 开工前确认真实存在，避免凭记忆写代码。工具 `D:/Install/JDK17/bin/javap.exe`；jar：
- `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-graph-core/2.1.0.1/spring-ai-alibaba-graph-core-2.1.0.1.jar`
- `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-agent-framework/2.1.0.1/spring-ai-alibaba-agent-framework-2.1.0.1.jar`

## 1. RunnableConfig 恢复入口（本 change 直接调用）

```text
RunnableConfig.Builder : threadId(String) / checkPointId(String) / nextNode(String) / resume()
                         / addHumanFeedback(InterruptionMetadata) / build()
RunnableConfig         : threadId() / checkPointId() / nextNode() -> Optional<String>
                         / withResume() / withNodeResumed(String) / isInterrupted(String)
                         / interruptData(String) -> Optional<Object>
```

- `nextNode()` 返回 `Optional<String>`，用于断言 pause 配置落在审批节点。
- `resume()` 在 Builder 与实例上均有；本 change 用 Builder 的 `resume()`。

## 2. InterruptionMetadata / ToolFeedback（批准/拒绝反馈）

```text
InterruptionMetadata.Builder : nodeId(String) / state(OverAllState) / interruptionId(String)
                               / addToolFeedback(ToolFeedback) / build()
InterruptionMetadata         : interruptionId() -> Optional<String> / toolFeedbacks() -> List<ToolFeedback>
ToolFeedback.Builder         : (builder() / builder(ToolFeedback))
ToolFeedback                 : getId() / getName() / getArguments() / getResult() / getDescription()
                               / getAllowedDecisions() / getResponse()
FeedbackResult(enum)         : APPROVED / REJECTED / EDITED / RESPONDED
```

## 3. 框架 HITL 支持（未直接接线，记录以备后续接真实 Agent）

```text
ToolPermissionPolicy         : evaluate(ToolCallRequest) -> Decision；ordered(Decision, Rule...)
Decision(enum)               : ALLOW / DENY / REVIEW
Rule                         : tool(String, Decision) / when(Predicate<ToolCallRequest>, Decision)
ToolCallRequest              : getToolName() / getArguments() / getToolCallId() / from(ToolCall)
ReactAgent                   : requiresToolConfirmation(ToolCall, RunnableConfig)
                               / interrupt(String, RunnableConfig) / getCompiledGraph()
CompiledGraph                : getPendingInterruption(RunnableConfig) -> Optional<InterruptionMetadata>
                               / stateOf(RunnableConfig) / updateState(RunnableConfig, Map)
HumanInTheLoopHook           : builder() / requiresConfiguredReview(ToolCallRequest)
                               / isConfirmed(RunnableConfig, ToolCall)
InterruptionHook             : INTERRUPTION_NODE_NAME / INTERRUPTION_FEEDBACK_KEY / builder()
```

## 4. 结论

- Day12 的 nextNode/withResume 可落地：Builder 的 `nextNode` / `resume` / `addHumanFeedback` 均存在，且可脱离真实 Graph 构造 `RunnableConfig` 对象做断言。
- D1=①下 HITL 有原生路径（`ToolPermissionPolicy.Decision.REVIEW` + `HumanInTheLoopHook`）；本 change 用领域 `ApprovalPolicy` 承载同一"读自治/写审批"语义，框架策略对象仅在 api-verify 记录，未接线（无真实 Agent 实例）。
- 本机无模型 key、无真实 Graph 续跑；端到端 pause→resume 执行链列为未覆盖项。
