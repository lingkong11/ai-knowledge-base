# KB-OPT-003 SSE 事件契约（冻结）

> 状态：frozen（用户 2026-12-09「按推荐来」确认 D1–D4 后冻结）
> 版本：1.0
> 边界：Server `RAGController` ↔ Client `ChatView.vue` / `api/index.ts`

## 1. 端点

| 方法 | 路径 | Content-Type | 成功 |
|---|---|---|---|
| POST | `/api/chat/stream-query` | `text/event-stream` | `SseEmitter`（直接返回，非 ResponseEntity 包装） |
| POST | `/api/chat/multi-kb-query` | `text/event-stream` | 同上 |

请求体：
```json
{ "sessionId": "uuid", "question": "string" }
```
```json
{ "knowledgeBaseIds": ["uuid"], "question": "string" }
```

## 2. 事件序列（严格顺序）

```
event: start
data: {"messageId":"uuid","sessionId":"uuid"}

event: sources
data: {"sources":[{"id":"chunk-uuid","documentId":"uuid","fileName":"string","score":0.92,"excerpt":"string"}]}

event: chunk
data: {"text":"增量文本"}

... 重复 chunk 若干 ...

event: done
data: {"messageId":"uuid","usage":{"promptTokens":0,"completionTokens":0}}

# 或异常路径：
event: error
data: {"code":"LLM_UPSTREAM_ERROR","message":"可读错误"}
```

## 3. 约束

- `done` **不得**携带答案正文；正文只在 `chunk` 中出现一次。
- `sources` 携带完整明细数组，**不得**只发数量；前端据此渲染来源卡片。
- 每个 `data` 必须是合法 JSON（前端统一 `JSON.parse`）。
- Mock 模式同样走完整事件序列；`chunk` 可按字切分，但 `usage` 为 0。
- 上游异常 → `event: error` 后 `emitter.complete()`，不得把错误文本塞进 `chunk`。
- 客户端断开 → `onCompletion` 清理，不落库半条消息。
- nginx `/api` 必须 `proxy_buffering off`，否则逐字失效。
- 流式结束后异步落库：USER 消息 + ASSISTANT 完整答案 + sources + 统计。

## 4. 前端解析规则

- 使用 `fetch` + `ReadableStream` + `AbortController`（支持停止生成）。
- 按 `\n\n` 分割事件块；块内按 `event:` / `data:` 行解析；保留跨 chunk 的缓冲区。
- `event` 缺省视为 `chunk`（兼容旧服务）。
- `chunk` → `msg += payload.text`；`sources` → 渲染来源卡片；`done` → 仅结束 loading；`error` → 提示并回滚占位消息。

## 5. 验收

- 首字节 < 2s（真实 key）；逐字到达而非一次性刷出。
- 停止生成能中断请求，不留半条脏消息。
- 来源卡片显示文件名/分数/片段，答案正文不重复。
- 会话历史查得到两条消息（USER + ASSISTANT）。
