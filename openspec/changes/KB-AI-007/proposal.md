# KB-AI-007 — HITL 审批边界（Day12：nextNode / withResume 接线）

## 状态

type: Build-Feature（L2，跨 agent domain / application / infrastructure / interfaces 四层）
branch: `feat/KB-AI-007`（dev@99395c6）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 授权

用户指令「Day12 HITL 的 nextNode/withResume 也做了」（2026-12-10）授权把 KB-AI-005 evidence §4 遗留的「nextNode/withResume 留给 Day12 HITL」落地。开发计划-v2.md §3/§4 的 Day12 = KB-AI-007 T2 HITL（pause → 批准/拒绝）。

## 范围

- **T1 审批判定与 pause 状态**：domain 定义 `ApprovalDecision` / `PendingApproval` / `ApprovalPolicy`；写工具（`leave_apply`）判定为需审批、读工具（`kb_search`）自治；pause 时把 pending 审批附到 `AgentRunState.nextNode`，不执行写工具、不熔断预算。
- **T2 批准/拒绝与 resume 续跑**：`ApprovalUseCase` 按 threadId 载入 pending，批准则续跑原工具并落盘、拒绝则不执行且原因回填；infrastructure 用 Graph Core `RunnableConfig.Builder.nextNode/resume/addHumanFeedback` 生成恢复配置（javap 实证见 api-verify.md）；新增 `POST /api/agent/approve` 与 `GET /api/agent/pending/{threadId}`。

## 非目标

- 不做 Day11 端到端主流程（RAG + Agent 一问一办）与 Day13–14 三演示脚本（KB-AI-007 T1/T3 的其余部分，另行开卡）。
- 不做前端 `client/` 页面（D5=①，第 3 周统一落地）；本 change 只交付后端 API 与可 curl 验证。
- 不接真实 ReactAgent 实例 / 模型 key；不改已冻结的 Checkpoint、Tool Calling、三重刹车契约。
- 不改 KB-AI-006（Token 计量/限流/降级）范围。

## 验收（SHALL）

- **SHALL-1** 给定写工具 `leave_apply` 的调用，`ApprovalPolicy` 判定 `REVIEW`；给定读工具 `kb_search`，判定 `ALLOW`。
- **SHALL-2** 给定需审批的调用，`AgentSessionUseCase` 返回 `PAUSED`，写工具 `execute` 未被调用，`AgentRunState.nextNode` 标记为审批等待节点，且 checkpoint 已落盘。
- **SHALL-3** 给定 PAUSED 的 threadId，`ApprovalUseCase.approve` 续跑原工具并产生提交结果、清空 pending 并落盘；`reject` 不执行工具、原因回填为 `REJECTED` 且不产生副作用。
- **SHALL-4** 给定 pending 审批，`GraphResumeConfigFactory` 产出的 `RunnableConfig` 带 `nextNode=审批节点`；批准路径调用 `resume()` 并附 `InterruptionMetadata.addHumanFeedback`，拒绝路径带 `REJECTED` 反馈；签名用 javap 核验。
- **SHALL-5** `POST /api/agent/call` 遇写工具返回 PAUSED；`GET /api/agent/pending/{threadId}` 返回待审批项（无 pending 返回 404）；`POST /api/agent/approve` 接受 approve/reject；domain 层保持 JDK-only。

## 依赖

- KB-AI-005 的 `AgentCheckpoint` / `AgentRunState` / `CheckpointPort` / `AgentSessionUseCase` 与 checkpoint 落盘链路。
- KB-AI-004 的 `ToolPort` / `ToolRegistry` / `ToolCallUseCase` / `ReActUseCase` / `TripleBrake`。
- Graph Core 2.1.0.1 的 `RunnableConfig.Builder.nextNode/resume/addHumanFeedback`、`InterruptionMetadata` / `ToolFeedback`、`CompiledGraph.getPendingInterruption/stateOf`（签名见 api-verify.md）。
- 本机无模型 key、无真实 ReactAgent 实例；审批与恢复用领域纯测试 + Graph Core 真实 `RunnableConfig` 对象断言，端到端 Graph 续跑列为未覆盖项。
