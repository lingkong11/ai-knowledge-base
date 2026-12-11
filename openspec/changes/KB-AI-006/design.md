# KB-AI-006 — G2 设计

- 状态：G2 已确认（2026-12-11 13:45 +08:00），进入 G3
- 前置：`proposal.md`（G1 已确认）+ `contract.md`（契约已冻结）

G2 确认记录：
- gate: G2 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 13:45 +08:00
- quote: 「确认，进入 G3」
- scope: design.md 的模块边界、装饰顺序、traceId 聚合与 MdcTaskDecorator、T1–T5 卡表预告。
- 依赖验证：`mvn dependency:get -Dartifact=io.github.resilience4j:resilience4j-bulkhead:2.4.0` / `...circuitbreaker:2.4.0` 均 EXIT=0

## 1. 选型与模块边界

| 关注点 | 选型 | 理由 |
|---|---|---|
| 并发限流 | Resilience4j **Bulkhead**，`maxWaitingDuration=0` | 无排队、立即拒绝；对应 K11 的"并发入口控制" |
| 失败熔断 | Resilience4j **CircuitBreaker**，程序化实例 | 失败率阈值 + 半开探测；不引入 starter/注解 AOP |
| Token 计量上下文 | 按 `traceId` 的 `ConcurrentHashMap` 聚合，非 ThreadLocal | SSE 异步线程不继承 ThreadLocal，必须按链路 ID 聚合 |
| MDC 到异步线程 | `MdcTaskDecorator` 注入 `applicationTaskExecutor` | 让流式 LLM 调用也能读到 traceId |
| 落库 | 新表 `token_usage_log`，不动 `api_call_log` | G1 决策 Q1；避免破坏既有 `/api/logs` 查询契约 |
| 降级可见 | `degraded/reason` 字段 + 前端轻量提示 | G1 决策 Q2；满足"降级且可见" |

**不引入** `resilience4j-spring-boot4` starter：用 core 模块在 `LlmPortFactory` 里程序化装配，避免与 KB-AI-016 的 `@RestController` AOP 互相干扰。

## 2. 类与职责

### shared

- `shared/domain/TokenCounts(int prompt, int completion, int total)`：跨层传递的纯值对象，避免 shared 反向依赖 modelgateway。
- `shared/domain/TokenUsageLog`：traceId / tenantId / userId / counts / degraded / reason / createdAt。
- `shared/domain/TokenUsageStore`：端口，`append(TokenUsageLog)` / `findByTraceId(traceId, tenantId)`。
- `shared/application/TokenMeter`：`register(traceId, tenantId, userId)`、`add(traceId, TokenCounts)`、`markDegraded(traceId, reason)`、`drain(traceId)`。内部用原子计数，drain 后移除条目，防止泄漏。
- `shared/infrastructure/JdbcTokenUsageStore`：JDBC 实现，INSERT 用 `ON CONFLICT (tenant_id, trace_id) DO NOTHING` 保证幂等。
- `shared/infrastructure/TokenMeterInterceptor`：`preHandle` 注册身份；`afterCompletion` drain 并落库（有 token 才写）。
- `shared/infrastructure/MdcTaskDecorator`：`TaskDecorator` 复制/清理 MDC map，通过 `BeanPostProcessor` 挂到 `applicationTaskExecutor`。
- `shared/interfaces/TokenUsageController`：`GET /api/logs/tokens?traceId=`，tenantId 取 principal。

### modelgateway

- `domain/LlmChunk` 增 `TokenUsage usage` 第三字段，保留两参构造器；`end()`  delegation 到三参。
- `infrastructure/SpringAiLlmAdapter.stream()`：记录最后一个带 usage 的 `ChatResponse`，结束帧附带 usage；无 usage 时为 null。
- `application/MeteringLlmPort`：`call()` 从 `LlmResponse.usage()` 记；`stream()` 包裹 sink，遇 `chunk.usage()!=null` 记；traceId 取 MDC，缺失则跳过计量（不抛错）。
- `application/ResilienceLlmPort`：组合 Bulkhead + CircuitBreaker 装饰 delegate，把 `BulkheadFullException` / `CallNotPermittedException` 转成 `LlmRejectedException(reason)`。
- `application/TokenBudgetGuard`：估算 prompt token，提供 `truncate context` 与 `overBudget` 判定；chars/token 可配置。
- `infrastructure/LlmPortFactory`：装配顺序 `Metering → Resilience(Bulkhead → CB) → Retrying → base`（计量在最外层，保证被拒绝前的 usage 也不丢；实际 usage 只在成功返回时产生）。
- `interfaces/GlobalExceptionHandler`：新增 `LlmRejectedException` 映射 429/503。

> 装饰顺序说明：Bulkhead 在 CircuitBreaker 外层，先做并发准入再做失败统计；Retrying 在最内层，重试不会绕过熔断统计（一次逻辑调用内的重试计为一次 CB 结果）。Metering 在最外层，拿到的是最终成功返回的 usage。

### conversation / client

- `conversation/application/RagQueryUseCase`：`answer()` / `stream()` 在渲染 prompt 前调用 `TokenBudgetGuard.guard(...)`；截断时只削 context 的尾部来源，保留 system/user 问题与最高分来源。
- `conversation/domain/RagAnswer` 与 `ChatDtos.DoneDto` 增 `degraded` / `reason`。
- `client/src/api/types.ts` 增可选字段；`ChatView.vue` 在 `done` 分支对 `degraded` 显示"已降级：<reason>"提示，不改变答案文本。

## 3. 执行时序

### 3.1 Token 计量

1. `TraceIdFilter` 写 traceId 到 MDC。
2. `TokenMeterInterceptor.preHandle` 从 principal 取 tenantId/userId，注册到 meter。
3. Controller → use case → `MeteringLlmPort` → Resilience → Retry → base provider。
4. base 返回 usage（call 的 `LlmResponse.usage()` / stream 的结束帧 usage）。
5. `MeteringLlmPort.add(traceId, counts)` 累加；`markDegraded` 记录降级原因。
6. `afterCompletion` drain → `JdbcTokenUsageStore.append`；无 usage 不写库。

SSE 场景依赖 `MdcTaskDecorator` 把 traceId 复制到 `applicationTaskExecutor` 线程；测试中用两个不同 traceId 并发断言不串号。

### 3.2 预算降级

- `estimate = ceil(promptChars / charsPerToken)`。
- `estimate > maxPromptTokens`：按分数从低到高丢弃 RAG context 片段，重新估算；仍超限则返回降级答案 `degraded=true, reason=CONTEXT_TRUNCATED`。
- 请求累计 usage `> maxTotalTokens`：直接返回降级答案 `reason=TOKEN_BUDGET`，不再调用模型。
- 降级答案明确说明"上下文超预算，已截断/跳过模型调用"，不静默返回空答案。
- Agent 的 `BudgetGuard` 原因码保持 `TOKEN_BUDGET`，不另造一套。

### 3.3 限流熔断

| 事件 | 转换 | HTTP |
|---|---|---|
| Bulkhead 无许可 | `LlmRejectedException(RATE_LIMITED)` | 429 |
| CircuitBreaker OPEN | `LlmRejectedException(CIRCUIT_OPEN)` | 503 |
| 其它 provider 异常 | 原样抛出，由既有 handler 处理 | 500（既有行为） |
| 首块后异常 | `RetryingLlmPort` 不重放（既有行为不变） | SSE error 事件 |

## 4. 状态与错误

| 状态 | 含义 | 进入条件 | 退出条件 |
|---|---|---|---|
| Bulkhead AVAILABLE | 有并发许可 | 当前占用 < maxConcurrent | — |
| Bulkhead REJECTED | 无许可 | 占用达上限 | 许可释放（下一个请求） |
| CB CLOSED | 正常统计 | 初始 / 探测成功 | 失败率超阈值 |
| CB OPEN | 快速失败 | 达到阈值 | waitDuration 到期 |
| CB HALF_OPEN | 有限探测 | OPEN 计时到期 | 成功→CLOSED；失败→OPEN |

- 所有拒绝都是**可见错误码**，不是静默返回空答案。
- 计量/落库失败只 warn，不改变业务结果（沿用 `CallLogger` 的既有策略）。

## 5. 测试策略（TDD 红灯先行）

| 卡 | 第一证据（红灯） | 覆盖点 |
|---|---|---|
| T1 | `TokenMeterTest` 中 `drain` 方法不存在 | register/add/drain、并发不串号、SSE 异步、幂等落库、租户过滤、无 usage 不写库 |
| T2 | `ResilienceLlmPortTest` 中类不存在 | Bulkhead 拒绝、CB OPEN/HALF_OPEN、异常映射、首块不重放 |
| T3 | `TokenBudgetGuardTest` 中方法不存在 | 估算、截断保留最高分、超总预算拒绝、degraded/reason 回显、Agent 原因码一致 |
| T4 | 前端类型缺少 `degraded` | DTO 字段、前端提示、旧响应缺省兼容 |
| T5 | — | 全量测试 + JaCoCo ≥90%、lint staged/dupes、真实 HTTP 冒烟 |

- 定向命令示例：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='TokenMeterTest,JdbcTokenUsageStoreTest,TokenMeterInterceptorTest,ResilienceLlmPortTest,TokenBudgetGuardTest,ConversationControllerTest' test`。
- 前端：`npm test` + `vue-tsc --noEmit` + `vite build`。
- 覆盖率：新增类行覆盖率 ≥90%；全量 JaCoCo 不低于当前 90.8%。

## 6. 风险与回滚

- **R1 SSE 异步丢 traceId**：用 `MdcTaskDecorator` 解决；若漏配，T1 测试会以两个 traceId 并发串号失败。
- **R2 Resilience4j 与 Boot 4 兼容**：选 2.4.0（已验证可解析， Boot 4 专用模块存在）；只用 core 模块，不碰 starter 自动配置。
- **R3 阈值误伤**：默认宽松（并发 4、失败率 50%、最小 5 次、开放 30s），并全部配置化；上线前可用极大阈值临时关闭保护效果。
- **R4 新表未创建**：`CREATE TABLE IF NOT EXISTS` 幂等，与 `schema.sql` / `docs/docker/init.sql` 同步；回滚时 drop table，代码回退到本 change 起点 `32a7752`。
- **R5 降级提示改变 UI**：只在 `degraded=true` 时新增提示，默认关闭；前端测试覆盖缺省字段不报错。

## 7. G3 预告（待确认）

- T1 Token 计量与 `token_usage_log`
- T2 Resilience4j 限流熔断
- T3 Token 预算降级与可见字段
- T4 前端提示与 K11 文档
- T5 G4 收口与证据
