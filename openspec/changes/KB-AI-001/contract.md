# KB-AI-001 Contract — Chat API 与模型配置

## 1. HTTP 契约

### `POST /api/chat`
- Request：`{"question": "字符串，必填，1..4000"}`
- Response 200：
  ```json
  {"answer":"...","provider":"mock|dashscope|openai","usage":{"promptTokens":12,"completionTokens":8,"totalTokens":20}}
  ```
- 错误：400 参数非法；500 模型调用失败（`{"error":"...","traceId":null}`）。密钥值禁止出现在 error 文本。

### `GET /api/chat/stream?question=...`
- Content-Type：`text/event-stream;charset=UTF-8`
- 事件：
  - `event: chunk` + `data: {"text":"增量文本","done":false}`
  - `event: done` + `data: {"provider":"...","totalTokens":N}`
  - `event: error` + `data: {"error":"错误摘要"}`，随后 complete
- 时序：逐块实时推送；首块前重试对客户端不可见；首块后失败不重放。
- 骨架阶段 `done.totalTokens` 为已推送字符数；正式 token 计量在 KB-AI-006 接入。

## 2. 配置（追加到 KB-AI-000 契约）

| yml 路径 | 环境变量 | 默认 |
|---|---|---|
| `llm.provider` | `LLM_PROVIDER` | `mock` |
| `llm.api.key` | `LLM_API_KEY` | 空 |
| `llm.api.url` | `LLM_API_URL` | 空（openai 兼容端点） |
| `llm.model` | `LLM_MODEL` | `qwen-plus` |
| `llm.temperature` | `LLM_TEMPERATURE` | `0.7` |
| `llm.max-tokens` | `LLM_MAX_TOKENS` | `2000` |
| `llm.chat.timeout-ms` | `LLM_TIMEOUT_MS` | `15000` |
| `llm.chat.max-attempts` | `LLM_MAX_ATTEMPTS` | `3` |
| `llm.chat.backoff-ms` | `LLM_BACKOFF_MS` | `300` |

> `LLM_API_KEY` 只允许从环境变量注入；禁止写入代码、测试资源、日志与证据文档。

## 3. 领域端口（编译期契约）

```java
record LlmRequest(String system, String user) {}
record LlmResponse(String text, String provider, TokenUsage usage) {}
record LlmChunk(String text, boolean done) {}
record TokenUsage(int promptTokens, int completionTokens, int totalTokens) {}
interface LlmPort {
  LlmResponse call(LlmRequest request);
  void stream(LlmRequest request, LlmStreamSink sink);
}
```

## 4. DDD 边界

domain 仅 JDK；`reactor`、`Spring AI`、`DashScope API` 只在 infrastructure；application 只依赖 domain 端口。

## 5. 安全

骨架阶段 `SecurityConfig` 放行 `/api/health` 与 `/api/chat/**`；其余仍要求认证。JWT 在后续 change 收紧。
