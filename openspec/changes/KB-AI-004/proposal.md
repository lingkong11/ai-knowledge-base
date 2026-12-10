# KB-AI-004 — Rerank 对比、Tool Calling 与 ReAct 三重刹车

## 状态

type: Build-Feature（L2，跨 evaluation / agent 两个限界上下文，D1–D5 决策后的首个 change）
branch: `feat/KB-AI-004`（dev@0442e69）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 背景

KB-AI-000~003 已交付模型链路、离线入库、权限预过滤、混合检索与评估基线（Hit Rate 0.8）。D1–D5 已拍板（`guide/decisions.md`）：

- D4 由"可砍"翻案为**做**，用户明确 Rerank 并入本 change 的 T0；
- D1 选 ① ReactAgent 框架（非建议的自建循环），三重刹车用框架原生钩子 + `ToolInterceptor` 去重；
- D2 选 ① managed checkpoint（本 change 只预留接口，Day8 再落地）；
- D5 选 ① client 全量页面（第 3 周落地，本 change 不碰前端）。

## 范围

- **T0 Rerank 对比**：`RerankPort` 端口 + Mock/DashScope 适配器 + Rerank 前后 Hit Rate 对比报告（复用 KB-AI-003 的 20 条 Golden Set）。离线评估用确定性重排证明机制，真实模型调用需 key 与文档正文，如实标注未端到端。
- **T1 Tool Calling**：1 读 1 写工具 + Bean Validation 前置校验（执行前）+ 结果回填；借 ReactAgent `Builder.methodTools(...)` 注册。
- **T2 三重刹车**：max 轮次 / Token 上限 / `tool+argsHash` 重复调用熔断；用框架 `maxTotalToolCalls` + `hooks` + `ToolInterceptor`。

## 非目标

- 不做 checkpoint 落盘（D2，Day8 / 后续 change）。
- 不做 HITL 审批（Day12 / 后续 change）。
- 不改前端（D5，第 3 周）。
- 不改已冻结的检索 SQL 下推契约（KB-AI-002/003）。

## 验收（SHALL）

- **SHALL-1** T0：给定同一 Golden Set，Rerank 前 / 后两份报告可复跑，且对比里给出 Hit Rate 数值与变化；Mock 模式下不依赖网络。
- **SHALL-2** T0：给定候选列表，Rerank 只重排不增删（结果 docId 集合不变），topN 参数生效。
- **SHALL-3** T1：给定非法参数，工具**未被执行**（计数器断言），校验错误回填给模型而非抛终端异常。
- **SHALL-4** T1：给定合法参数，读/写两个工具各执行一次，结果回填进消息序列。
- **SHALL-5** T2：给定模型反复返回同一 tool call，`maxTotalToolCalls` 处停止；给定同一 `tool+argsHash` 重复，第 2 次起熔断；给定超预算上下文，走降级路径。
- **SHALL-6** 三卡 domain 层 JDK-only，不 import Spring / SDK。

## 依赖

- KB-AI-003 的 `golden-set.json`（20 条）、`EvaluateUseCase`、`HitRateCalculator`、`FailureClassifier`。
- 已核验的框架 API（`javap` 实证，见 `api-verify.md`）：`ReactAgent.Builder` 的 `maxTotalToolCalls` / `maxCallsPerTool` / `hooks` / `toolInterceptors` / `saver` / `getStateGraph()`；`DashScopeRerankModel`。
