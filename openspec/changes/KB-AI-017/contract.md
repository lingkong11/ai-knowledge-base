# KB-AI-017 — 契约（冻结）

## 1. 后端新增 SSE 端点

```
GET /api/conversation/stream?question={q}&kbIds={id1,id2}&topK={n}
```

- 鉴权：Bearer JWT；tenantId **只取 principal**（`TenantResolver.currentTenantId(null)`），
  忽略请求中的任何 tenantId（无请求体）。
- 查询参数：
  - `question`：`@NotBlank`，长度 ≤ 4000（对齐 `ConversationDtos.QueryRequest`）。
  - `kbIds`：可选，逗号分隔的知识库 id 列表；**空/省略 = 不收窄 = 检索本租户全部知识库**。
  - `topK`：可选，默认 5，最小 1。
- 响应：`text/event-stream`，SSE 事件序列（**完全复用 ChatController 事件名与字段**，前端解析器无需改）：
  - `chunk`：`{"text": "...", "done": false}`
  - `done`：`{"provider": "...", "totalTokens": n}`（**不含 sources**）
  - `error`：`{"error": "..."}`
- **真实来源不走 SSE**：流式只输出答案文本；前端在流结束后另调已有非流式端点
  `POST /api/conversation/query`（同 `question`/`kbIds`/`topK`）拿 `RagAnswer.sources` 展示。
  这是用户明确选择（选项"复用非流式 query 拿来源"），代价是**两次检索+模型调用**，
  两次同源同参、检索结果确定性强，答案文本与来源语义一致；如实记录成本，不伪装成一次调用。
- `SourceRef`（沿用后端 `conversation.domain.SourceRef` 字段，逐字段镜像）：
  ```
  {"chunkId": string, "docId": string, "content": string, "score": number, "source": string}
  ```

### 兼容约束

- `done` 事件契约不变（仍为 `DoneDto(provider, totalTokens)`），裸聊 `/api/chat/stream` 与本端点完全兼容。
- `kbIds` 跨租户或不存在：SQL `WHERE tenant_id = ? AND kb_id IN (...)` 自然过滤，返回空命中，不报错、不越权。

## 2. 后端 application 变更

- `RagQueryUseCase.stream(FilterSpec spec, String question, LlmStreamSink sink)`：
  ① `search.apply(spec, question)`；② 映射 `List<SourceRef>`；③ `contextBuilder.build`；
  ④ render prompt（含 resolver）；⑤ `llmPort.stream(request, sink)`。
  use case 只负责流式输出答案文本，来源由前端另调非流式 `query` 获取。
- `ConversationConfig` 装配不变（复用同一 `RagQueryUseCase` Bean）；新增 Controller 端点。

## 3. 前端契约镜像（types.ts 新增）

```ts
export interface SourceRefDto {
  chunkId: string; docId: string; content: string; score: number; source: string;
}
export interface RagAnswerDto {
  answer: string; sources: SourceRefDto[];
  promptTokens: number; completionTokens: number; totalTokens: number;
}
```

- `DoneDto` 契约不变，RAG 流与裸聊流共用同一 SSE 解析器。
- `ragQuery(question, kbIds, topK)`：调 `POST /api/conversation/query` 拿 `RagAnswerDto`（含 sources）。
- `buildStreamUrl` 扩展为支持 `kbIds`/`topK` 查询参数追加（保持 question 编码不变）。

## 4. 前端行为契约

- 知识库范围 UI：多选复选框列表 + "全部知识库"快捷项，数据源 `listKnowledgeBases()`（当前租户）。
- "全部"选中或无任何勾选 → 请求不带 `kbIds`（空 = 全部）。
- 部分勾选 → `kbIds` = 勾选的 id 逗号拼接。
- 来源区渲染 `RagDoneDto.sources`（真实），移除 `demoSources` 假数据。
