# KB-AI-006 — 契约冻结（G1）

> 本文件在 G2 前冻结；实现不得单方面改字段名、类型、错误码与状态语义。

## 1. 数据：新增 `token_usage_log`

```sql
CREATE TABLE IF NOT EXISTS token_usage_log (
    id BIGSERIAL PRIMARY KEY,
    trace_id TEXT NOT NULL,
    tenant_id TEXT NOT NULL,
    user_id TEXT,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    degraded BOOLEAN NOT NULL DEFAULT false,
    reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_token_usage_trace ON token_usage_log(tenant_id, trace_id);
CREATE INDEX IF NOT EXISTS idx_token_usage_trace ON token_usage_log(tenant_id, trace_id, created_at);
```

- 一次 HTTP 请求一条记录，按 `(tenant_id, trace_id)` 唯一；重复 flush 走 `ON CONFLICT DO NOTHING`。
- `api_call_log` 结构与查询**不变**；token 日志通过 traceId 关联。
- `degraded` / `reason` 记录本次请求是否发生预算降级及原因码。

## 2. 端口与领域

- `LlmChunk` 增第三字段 `TokenUsage usage`（可为 null），保留原两参构造器兼容旧调用：
  `record LlmChunk(String text, boolean done, TokenUsage usage)`。
- `SpringAiLlmAdapter.stream()` 在结束帧附带最后一次 `ChatResponse` 的 usage；无 usage 时为 null。
- `TokenMeter`（shared/application）：`add(traceId, TokenUsage)` / `drain(traceId)`，按 traceId 聚合，供同步与 SSE 异步线程共用。
- `TokenMeterInterceptor`：web `afterCompletion` 调用 `drain` 写 `token_usage_log`；无 usage 不写库。

## 3. 韧性装饰器（Resilience4j）

- 依赖：`io.github.resilience4j:resilience4j-bulkhead:2.4.0`、`io.github.resilience4j:resilience4j-circuitbreaker:2.4.0`（以及必要 core 传递依赖）。
- 不使用 `resilience4j-spring-boot4` starter / 注解 AOP；在 `LlmPortFactory` 里程序化构建实例并装饰，避免与现有 `@RestController` 日志切面相互干扰。
- 装饰顺序（外→内）：`ResilienceLlmPort(Bulkhead → CircuitBreaker → RetryingLlmPort → base provider)`。
- **Bulkhead（并发限流）**：`maxConcurrentCalls = llm.resilience.max-concurrent`，`maxWaitingDuration = 0`；获取不到许可抛 `BulkheadFullException`，映射为 `LlmRejectedException(RATE_LIMITED)`，不进入 delegate，不影响已推送首块。
- **CircuitBreaker（失败熔断）**：`failureRateThreshold = 50%`、`minimumNumberOfCalls = 5`、`slidingWindowSize = 20`、`waitDurationInOpenState = 30s`、`permittedNumberOfCallsInHalfOpenState = 2`（均配置化）；OPEN 期间 `CallNotPermittedException` 映射为 `LlmRejectedException(CIRCUIT_OPEN)`；HALF_OPEN 探测成功关闭、失败重新 OPEN。
- 原因码枚举：`RATE_LIMITED`、`CIRCUIT_OPEN`、`TOKEN_BUDGET`、`CONTEXT_TRUNCATED`、`NONE`。
- 配置键沿用 `llm.resilience.*`；Bulkhead 对应 `max-concurrent`，CircuitBreaker 对应 `failure-rate-threshold` / `minimum-calls` / `open-duration-ms`，其余取 Resilience4j 默认值并在 design 中固定。

## 4. HTTP 契约

### 4.1 新增只读端点

```text
GET /api/logs/tokens?traceId=<traceId>
```

- 鉴权：沿用现有 SecurityConfig（受保护）。
- tenantId 只取 principal；跨租户 traceId 返回 `[]`。
- 响应：`TokenUsageLogDto(traceId, promptTokens, completionTokens, totalTokens, degraded, reason, createdAt)` 数组，按 createdAt 升序。

### 4.2 错误映射

| 场景 | HTTP | 响应体 |
|---|---|---|
| 并发超限 | 429 | `{"error":"RATE_LIMITED"}` |
| 熔断打开 | 503 | `{"error":"CIRCUIT_OPEN"}` |
| 预算拒绝 | 200（可见降级，不是错误） | `degraded=true`, `reason=TOKEN_BUDGET` |
| 上下文截断 | 200 | `degraded=true`, `reason=CONTEXT_TRUNCATED` |
| 跨租户查 token 日志 | 200 | `[]` |

### 4.3 既有响应新增可选字段

- `ChatDtos.DoneDto` 增 `boolean degraded`、`String reason`（默认 false/null）。
- `conversation/domain/RagAnswer` 及 `RagAnswerDto` 增同名字段，JSON 缺失时前端按 false/null 处理。
- 前端 `ChatView.vue` 收到 `degraded=true` 时显示"已降级：<reason>"提示，不改变答案渲染。

## 5. 配置（`application.yml` / `.env.example`）

```yaml
llm:
  resilience:
    max-concurrent: ${LLM_MAX_CONCURRENT:4}
    failure-rate-threshold: ${LLM_FAILURE_RATE_THRESHOLD:0.5}
    minimum-calls: ${LLM_CIRCUIT_MIN_CALLS:5}
    open-duration-ms: ${LLM_CIRCUIT_OPEN_MS:30000}
  budget:
    max-prompt-tokens: ${LLM_MAX_PROMPT_TOKENS:6000}
    max-total-tokens: ${LLM_MAX_TOTAL_TOKENS:12000}
    chars-per-token: ${LLM_CHARS_PER_TOKEN:4}
```

- 默认宽松，mock provider 下不误伤；所有阈值可变，测试用极小值构造红灯。
- `max-total-tokens` 默认与 `agent.token-budget` 一致，避免两套预算互相打架。

## 6. 行为边界

- 计量失败、熔断统计失败、日志写库失败：一律吞掉并 warn，主流程返回正常结果或明确拒绝原因。
- 首块已推送后不得因熔断/限流中断流或重放；拒绝只发生在调用入口。
- 不改变 tenantId/kbIds 过滤规则，不改变 RAG/Agent 既有领域模型语义。
