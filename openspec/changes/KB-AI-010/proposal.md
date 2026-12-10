# KB-AI-010 — 端到端主流程：一问一办（Day11）

## 状态

type: Build-Feature（L2，新增 conversation context，编排已有 retrieval / modelgateway / agent 能力）
branch: `feat/KB-AI-010`（dev@a582e98）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 授权

用户指令「先做 Day11 端到端主流程」（2026-12-10）授权把开发计划-v2.md §3 的 Day11「串主流程：RAG 答制度 + Agent 提交申请」落地。KB-AI-007 proposal 的非目标明确把 Day11 列为「另行开卡」，故新开 KB-AI-010。

## 范围

- **T1 RAG 带来源回答编排**：新增 `conversation` context。domain 定义 `SourceRef` / `RagAnswer`（JDK-only）；application 的 `RagQueryUseCase` 把检索命中拼成 context 注入 prompt，返回带逐字段来源的回答；`ContextBuilder` 负责片段编号与空检索降级。
- **T2 一问一办端到端编排与端点**：`OneShotQueryUseCase` 一次调用先答制度（带来源）再提交申请（写工具 `leave_apply` 触发 pause），返回 answer + sources + threadId + 审批结果；新增 `POST /api/conversation/query`（仅 RAG）与 `POST /api/conversation/one-shot`（一问一办），审批续跑复用 KB-AI-007 的 `POST /api/agent/approve`。

## 非目标

- 不改 KB-AI-001 的 ChatUseCase / PromptRenderer 契约，不新增模型调用路径；`RagQueryUseCase` 只复用 `LlmPort` + `PromptRenderer`。
- 不改 KB-AI-002/003 的检索 SQL、过滤下推、RRF 融合；本 change 只消费 `HybridRetrievalUseCase.search(FilterSpec, question)` 的既有输出。
- 不改 KB-AI-005/007 的 checkpoint、三重刹车、审批判定与续跑契约；只编排调用。
- 不接真实 ReactAgent 实例 / 模型 key / PG；本机无凭据，用纯领域测试 + Spring MockMvc（memory provider + H2）验证。
- 不做 Day13–14 三演示脚本（curl / 极简 HTML，另卡）；前端 `client/` 页面已在 KB-AI-009 落地，本 change 不重复。

## 验收（SHALL）

- **SHALL-1** 给定检索命中列表，`RagQueryUseCase` 拼出的 context 逐条含 chunkId 与 content，prompt 的「检索到的制度片段」段非空，返回 answer 与逐字段映射的 sources。
- **SHALL-2** 给定空检索命中，`ContextBuilder` 产出空 context，用例仍调用模型且 sources 为空列表（不编造来源）。
- **SHALL-3** 给定一问一办请求，`OneShotQueryUseCase` 先产出带来源回答，再以给定 threadId 调用写工具；`leave_apply` 触发 `PAUSED`，返回的 threadId 可被 `GET /api/agent/pending/{threadId}` 读到待审批项，批准后续跑成功。
- **SHALL-4** `POST /api/conversation/query` 与 `POST /api/conversation/one-shot` 可用；非法参数（空 question / 空 threadId）返回 400；`conversation` domain 层保持 JDK-only。

## 依赖

- KB-AI-003 的 `HybridRetrievalUseCase` / `FilterSpec` / `RetrievedChunk`。
- KB-AI-001 的 `LlmPort` / `PromptRenderer.render(question, context)` / `LlmResponse` / `TokenUsage`。
- KB-AI-004 的 `ReActUseCase`、`KB-AI-005` 的 `CheckpointPort`、`KB-AI-007` 的 `AgentSessionUseCase` / `ApprovalPolicy` 与 `POST /api/agent/approve`。
- 本机无模型 key、无 PG；真实端到端（图执行 + 真实模型 + pgvector）列为未覆盖项。
