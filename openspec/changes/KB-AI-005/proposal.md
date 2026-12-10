# KB-AI-005 — Checkpoint 落盘与 threadId 恢复

## 状态

type: Build-Feature（L2，跨 agent domain / application / infrastructure / interfaces 四层）
branch: `feat/KB-AI-005`（dev@6325312）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 授权

用户指令「开始下一步」（2026-12-10）授权执行 `开发计划-v2.md` §4 的下一 change。D2 已拍板为 ① Graph Core managed checkpoint（PostgreSQL），见 `guide/decisions.md`。

## 范围

- **T1 Checkpoint 落盘**：domain 定义 `AgentCheckpoint` / `CheckpointPort`；infrastructure 用 Graph Core `BaseCheckpointSaver` 写入 checkpoint，生产 bean 为 `PostgresSaver`（`CREATE_IF_NOT_EXISTS`，`dropTablesFirst=false`）。
- **T2 重启恢复**：`TripleBrake` 支持快照/回填；`AgentSessionUseCase` 按 threadId 载入状态、续跑工具调用并再次落盘；提供 `POST /api/agent/call` 与 `GET /api/agent/checkpoint/{threadId}` 两组 API。

## 非目标

- 不做 HITL pause / 审批回调（Day12 / KB-AI-007）。
- 不做 Token 计量拦截器、限流熔断、预算降级（Day9 / KB-AI-006）。
- 不改已冻结的 Rerank、检索、Tool Calling、三重刹车契约。
- 不改前端（D5=①，第 3 周统一落地）。

## 验收（SHALL）

- **SHALL-1** 给定 threadId 与 AgentRunState，checkpoint 写入 saver 后 `load(threadId)` 返回等价 state；同一 threadId 第二次写入生成新 checkpointId，历史可查。
- **SHALL-2** 给定 `PostgresSaver` 配置，生产使用 managed checkpoint；`createTables=true`、`CREATE_IF_NOT_EXISTS`、`dropTablesFirst=false` 三项配置有测试断言，重启不删表。
- **SHALL-3** 给定已落盘的 threadId，新建 `AgentSessionUseCase` 实例后恢复步数、token、seenCalls；同一 `tool+argsHash` 第 3 次调用仍按 `DUPLICATE_CALL` 熔断。
- **SHALL-4** 给定未知 threadId，恢复返回空 checkpoint，首次调用从零预算开始并落盘。
- **SHALL-5** `GET /api/agent/checkpoint/{threadId}` 返回落盘 checkpoint；`POST /api/agent/call` 返回带原因码的调用结果；domain 层保持 JDK-only。

## 依赖

- KB-AI-004 的 `ToolCallUseCase` / `ReActUseCase` / `TripleBrake` / `ToolCallKey`。
- Graph Core 2.1.0.1 的 `PostgresSaver` / `MemorySaver` / `H2Saver` / `BaseCheckpointSaver` / `Checkpoint.Builder` / `RunnableConfig.Builder`（签名见 `api-verify.md`）。
- 本机无 PG daemon；T1/T2 用官方 `MemorySaver` 与 `H2Saver` 做可复跑证据，真实 PG 端到端列为未覆盖项。
