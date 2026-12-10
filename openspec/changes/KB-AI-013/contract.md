# KB-AI-013 — 契约

## 领域（JDK-only）

```java
public enum CallNode { HTTP, RETRIEVAL, LLM, TOOL }

public record CallLog(
    String traceId, String tenantId, String userId,
    CallNode node, String method, String path,
    long durationMs, boolean success, String errorCode,
    Instant createdAt
) {}

public interface CallLogStore {
    void append(CallLog log);
    List<CallLog> findByTraceId(String traceId, String tenantId);
}
```

## MDC key

| key | 来源 |
|---|---|
| `traceId` | 入站 header 或新生成 |
| `tenantId` | `AuthPrincipal.tenantId()`（鉴权关闭时为空） |
| `userId` | `AuthPrincipal.username()` |

## HTTP

- 所有响应（含错误）带 `X-Trace-Id` 头。
- `GET /api/logs?traceId=...` → `List<CallLogResponse>`（字段同 CallLog，node 为大写枚举名）。
  - 缺 `traceId` → 400 `{"error":"traceId 必填"}`。
  - 跨租户 → `[]`。

## DDL

```sql
CREATE TABLE IF NOT EXISTS api_call_log (
    trace_id TEXT NOT NULL,
    tenant_id TEXT NOT NULL,
    user_id TEXT,
    node TEXT NOT NULL,
    method TEXT,
    path TEXT,
    duration_ms BIGINT NOT NULL,
    success BOOLEAN NOT NULL,
    error_code TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_api_call_log_trace ON api_call_log(tenant_id, trace_id, created_at);
```
