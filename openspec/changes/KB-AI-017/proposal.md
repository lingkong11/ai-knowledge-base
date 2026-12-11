# KB-AI-017 — 智能问答按知识库范围检索（流式 RAG）

- 类型：Build-Change（L2，跨 conversation / retrieval / interfaces / client；后端新增流式 RAG 端点 + 前端真实接线）
- 日期：2026-12-11
- 状态：G1 待用户确认（三项决策已定：多选 / 流式 RAG / 空 kbIds=全部）
- 分支：`feat/KB-AI-017`（从 dev@b5d893f）

## 现象与根因

用户要在智能问答页"选择查询的知识库范围"，但当前页面：

- `client/src/views/ChatView.vue:146-153` 的"知识库范围"下拉是**硬编码三个假选项**（全部知识库/产品需求文档库/客服知识中心），无 `v-model`、无真实数据，选择不产生任何效果。
- 问答请求 `chatOnce()`→`POST /api/chat`、`sendStream()`→`GET /api/chat/stream`，两者都是**裸 LLM 聊天**，不带 `kbIds`、不检索知识库、不返回真实来源；来源区 `demoSources` 是演示假数据。
- 后端 `POST /api/conversation/query` 早已支持 `kbIds` 范围过滤与真实来源（`RagAnswer`），但非流式，且前端未接。
- 历史边界：KB-AI-009 曾把"真实来源展示"列为范围外（当时 chat 契约无来源字段）；KB-AI-010 做了 conversation 后端但明确不接前端。本次正是补上这条断链。

## 目标

1. 后端：在 `RagQueryUseCase` 新增流式方法 `stream(FilterSpec, question, LlmStreamSink)`——复用现有检索 + context 组装，改用 `LlmPort.stream()` 逐块输出；新增 `GET /api/conversation/stream` SSE 端点，参数 `question`、`kbIds`（可重复/逗号分隔）、`topK`，tenantId 只取 principal。
2. 前端：知识库范围改为**多选**（复选列表 + "全部"快捷项，数据来自真实 `listKnowledgeBases()`）；问答默认走流式 RAG（SSE），把选中 kbIds 随请求带上；来源区改为渲染 RAG 真实来源（不再用 `demoSources`）。
3. 安全：tenantId 恒取 principal；kbIds 只在本租户内收窄（SQL 下推 `tenant_id = ? AND kb_id IN (...)`），跨租户 kbId 不会越权命中。

## 非目标

- 不改 `/api/chat`、`/api/chat/stream` 裸聊端点（保留，供非 RAG 场景）。
- 不改 `POST /api/conversation/query` 非流式端点的现有契约。
- 不改检索/融合算法本身（kbIds 过滤能力已存在）。
- 不做会话历史持久化、不做多轮上下文（沿用当前单问单答语义）。
- 不 push、不打 tag；合并需用户确认。

## 验收（WHEN-THEN）

- WHEN 打开智能问答页 THEN 知识库范围显示当前租户的真实知识库列表（多选）+ "全部"选项（默认）。
- WHEN 勾选部分知识库并提问 THEN SSE 流式返回的答案只基于所选库检索，`done` 事件带真实来源；跨租户/未选库内容不出现。
- WHEN 选择"全部"（不传 kbIds） THEN 检索本租户全部知识库（与现有一问一办行为一致）。
- WHEN 检索无命中 THEN 仍流式返回模型按"依据不足"约束作答，sources 为空数组，不编造来源。
- WHEN 未登录/跨租户访问 THEN 401/来源不可见，不泄露其他租户知识库。
- 门禁：后端全量测试 + JaCoCo ≥90%；前端测试/类型检查/构建；lint staged/dupes 零 block。

## 任务类型与门禁裁剪

- type = Build-Change（L2）：G1 规格 → G2 方案 → G3 卡表 → 内环 → G4 → G4.5。
- 契约变更（新增 SSE 端点 + 前端请求体）已冻结于 `contract.md`。
