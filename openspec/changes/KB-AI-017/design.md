# KB-AI-017 — 方案设计

## 1. 总体思路

后端已有两件事：① `/api/conversation/query`（检索→context→模型→带来源的非流式答案，支持 kbIds）；
② `LlmPort.stream()`（逐块输出）。本次把两者拼成**流式 RAG**：RagQueryUseCase 复用检索/context/prompt
组装逻辑，把 `llmPort.call()` 换成 `llmPort.stream()`；新增 SSE 端点带 kbIds。
前端把假下拉换成真实多选知识库，问答改走新的 SSE 端点，来源另调非流式 query 拿。

## 2. 模块边界

| 层 | 改动 | 复用 |
|---|---|---|
| `conversation/domain` | 不动（`RagAnswer`/`SourceRef`/`ContextBuilder` 就绪） | 全部 |
| `conversation/application` | `RagQueryUseCase` 加 `stream(FilterSpec,String,LlmStreamSink)` | 检索/context/prompt/resolver 私有方法抽出来与 `answer()` 共用 |
| `conversation/interfaces` | `ConversationController` 加 `GET /stream` | `TenantResolver`、`spec()`、`@ExceptionHandler` |
| `conversation/infrastructure` | 不动（同一 Bean） | `ConversationConfig` |
| `client/api` | `types.ts` 加 `SourceRefDto`/`RagAnswerDto`；`client.ts` 加 `ragQuery`；`kb.ts` 加 `buildRagStreamUrl` | `postJson`/`authHeaders` |
| `client/views/ChatView.vue` | 多选知识库组件、流走 RAG 端点、流后拉来源 | SSE 解析/累加器/session store |

## 3. 关键决策

- **流式来源传递**：用户选"复用非流式 query 拿来源"——SSE `done` 契约不变，前端流结束后另调
  `POST /api/conversation/query` 拿 `sources` 展示。代价：两次检索+模型调用，同源同参。
  不引入有状态的服务端缓存，不扩 SSE 契约。
- **tenantId 安全**：新端点无请求体，tenantId 只能来自 principal（`TenantResolver.currentTenantId(null)`）；
  `spec()` 复用既有方法，kbIds 仍只在本租户内收窄。
- **kbIds 解析**：`GET` 查询参数 `kbIds=a,b,c` → 拆分为 `List<String>`，去空白、去重、保序；空串→`List.of()`（=全部）。
- **prompt 一致性**：`stream()` 与 `answer()` 共用同一 render 逻辑（含 PromptSpecResolver），
  抽取私有 `renderPrompt(spec, question, context)`，避免两处漂移。

## 4. 状态与错误

- 检索无命中：`ContextBuilder.build` 返回空串，prompt 仍含"依据不足说不确定"约束，
  流式正常输出，`query` 返回 `sources: []`——不编造来源。
- SSE 错误：沿用 ChatController 模式（异步线程 try/catch → `error` 事件 + `completeWithError`）。
- `question` 空/超长、`topK` 非法：Spring validation 400（端点用 `@RequestParam` + 显式校验，或 DTO 绑定）。
- 前端拉来源失败（`query` 非 2xx）：不覆盖已流式出的答案，来源区留空 + toast 提示，不伪造。

## 5. 测试策略

- **后端红灯先行**：
  - `RagQueryUseCaseTest` 加 `stream` 用例：`FakeLlm` 实现 `LlmPort.stream` 逐块写 sink，
    断言 chunk 顺序、prompt 含检索 context、`sources` 映射走 `answer()` 路径不受影响。
  - `ConversationControllerTest` 加 `GET /api/conversation/stream` 用例：MockMvc SSE，
    断言 `kbIds` 被传入 FilterSpec、跨租户 tenantId 不被请求参数覆盖。
- **前端红灯先行**（node strip-types 测试）：
  - `buildRagStreamUrl`：question 编码 + kbIds/topK 追加。
  - `ragQuery`：POST body 字段与后端 DTO 一致。
- **影响面**：`ChatControllerTest`（裸聊 SSE 不受影响）、`ConversationControllerTest` 既有用例、
  `RagQueryUseCaseTest` 既有用例、前端全部 node 测试。
- **覆盖率**：改动类行覆盖 ≥90%（仓库级门槛）；JaCoCo 全量复核。

## 6. 风险与回滚

- 风险：两次调用（流式 + query）成本翻倍；答案文本与来源来自两次独立推理，极端情况下措辞可能略有差异，
  但检索结果同源同参、来源字段真实，不伪装。
- 风险：SSE 异步线程中 `TenantResolver`/`SecurityContext` 是否可见——`currentTenantId` 在进入异步前于
  Controller 主线程求值并封入 `spec`，异步线程不读 SecurityContext（与 ChatController 现有做法一致）。
- 回滚：删除新 SSE 端点与 `stream()` 方法，前端恢复原 `sendStream`；`git revert -m 1 <merge>`（保留分支）。
- 不 push、不打 tag；合并需用户确认。
