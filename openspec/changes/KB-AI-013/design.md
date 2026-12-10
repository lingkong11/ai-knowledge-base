# KB-AI-013 — 设计

## 分层与依赖方向

```
shared/domain     CallNode(枚举) / CallLog(record) / CallLogStore(端口)     JDK-only
shared/application  CallLogger（读 MDC + 计时 + 落端口）
shared/infrastructure TraceIdFilter / JdbcCallLogStore / ObservabilityConfig
shared/interfaces   CallLogController（GET /api/logs）
```

- domain 仅 JDK，不感知 Servlet / SLF4J / JDBC。
- CallLogger 是 application 服务，通过 `org.slf4j.MDC` 读 traceId/tenantId/userId（过滤器写入），
  写失败吞异常，不影响主流程。
- tenantId 唯一来源仍是 KB-AI-011 的 principal；过滤器从 `SecurityContextHolder` 读取后写 MDC。

## traceId 生命周期

1. `TraceIdFilter`（`@Order(HIGHEST_PRECEDENCE)`）在请求进入时读 `X-Trace-Id`：
   - 有值（32 位十六进制）→ 原样透传；否则生成 32 位小写十六进制。
   - 写 MDC `traceId`，并 `response.setHeader("X-Trace-Id", id)`。
2. `shouldNotFilterAsyncDispatch` 返回 false，SSE 异步分发重入时复用 request attribute 中的 id，MDC 重写。
3. `finally` 清理 MDC，避免线程池复用串号。

## 四类节点打点（统一 Try/Finally）

| 节点 | 切入点 | 打点位置 |
|---|---|---|
| HTTP | `TraceIdFilter.doFilterInternal` 外层 | finally 记 status/success/duration |
| RETRIEVAL | `HybridRetrievalUseCase.search` | 可选 `CallLogger` 字段，try/finally |
| LLM | `ChatUseCase.chat/stream`、`RagQueryUseCase.answer` | 可选 `CallLogger` 字段，try/finally |
| TOOL | `ToolCallUseCase.call` | 可选 `CallLogger` 字段，try/finally |

所有切入点保留既有构造器（传 null logger），不破坏老测试。

## 落库与脱敏

`api_call_log(trace_id, tenant_id, user_id, node, method, path, duration_ms, success, error_code, created_at)`。

- 只记元数据：`method`、`path` 为 HTTP 方法/URI 模板，不含 query、body、Prompt、token。
- `error_code` 只记异常简单类名或固定错误码，不记堆栈与正文。
- 索引 `(tenant_id, trace_id, created_at)`。

## 查询端点

`GET /api/logs?traceId=<id>`：`TenantResolver.currentTenantId(null)` 取租户 → `CallLogStore.findByTraceId(traceId, tenantId)`；
缺参 400；跨租户返回空列表；按 `created_at` 升序。

## 失败隔离

`CallLogger.record()` 内部 catch 所有 RuntimeException，仅 `log.warn`；过滤器、业务用例均不因日志失败而改变行为。
