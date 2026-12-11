# KB-AI-006 — Token 计量 / 限流熔断 / 预算降级（Day9 工程化）

- 类型：Build-Change（L2；跨 shared / modelgateway / conversation / agent / interfaces / client）
- 日期：2026-12-11
- 状态：G1 已确认（2026-12-11 13:35 +08:00），进入 G2
- 分支：`feat/KB-AI-006`（从 dev@32a7752）
- 授权：用户 2026-12-11 13:29 指令「@skill:develop-loop-skill 进入 KB-AI-006」

G1 确认记录：
- gate: G1 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 13:35 +08:00
- quote: 「确认，进入 G2」「新建 token_usage_log」「API 字段 + 前端提示」「引入 Resilience4j」
- scope: proposal.md 的范围/非目标/SHALL 验收与 contract.md 的契约；Q1/Q2/Q3 按上述选择执行，Q3 覆盖原“零新依赖”推荐。

## 现象与根因

K11 的四条工程化映射里，"LLM 在事务外"已由现有 application/infrastructure 分层保证，其余三条尚未落地：

- `guide/week2-agent/K11-工程化映射.md:3` 明确标注限流熔断 / Token 降级 / Interceptor 计量未实现。
- `modelgateway/application/RetryingLlmPort.java:14` 只有重试与首块后不重放，没有并发上限与失败熔断。
- `modelgateway/domain/LlmChunk.java:6` 没有 usage 字段；`SpringAiLlmAdapter.java:65-72` 只在非流式 `call()` 解析 usage，流式无法计量。
- `CallLog.java` / `docs/docker/init.sql:108-119` 的 `api_call_log` 没有 token 字段；`ChatUseCase.java:74-79` 只记录耗时，不记录 token。
- `agent/domain/BudgetGuard.java:22` 已有 token 刹车，但只在 Agent 内部生效，不覆盖 chat / RAG 的请求维度预算。
- 结果是不可观测、不可审计：出问题后无法按 traceId 回答"这次请求烧了多少 token"，外部模型过载时也没有入口保护。

## 目标

1. **请求维度 Token 计量**：新增 `token_usage_log` 表与 `TokenMeterInterceptor`，按 traceId 汇总本请求所有 LLM call/stream 的 prompt/completion/total tokens，请求结束落库；新增按 traceId 查询的只读端点。
2. **限流与熔断**：引入 Resilience4j 2.4.0 core 模块（Bulkhead 并发限流 + CircuitBreaker 失败熔断），以程序化装饰器包在 `LlmPort` 外层，配置化阈值；拒绝时返回明确原因码并映射为 429/503，不静默失败。
3. **预算降级**：prompt 调用前做 token 估算与上下文截断；累计 usage 超预算时走可见降级（明确提示 + reason），不再继续调用模型；Agent 现有 `BudgetGuard` 原因码与新预算对齐。
4. **降级可见**：SSE `done` 与 RAG 回答增 `degraded` / `reason` 字段（默认 false/null，向后兼容）；前端问答页对 degraded 显示轻量提示。
5. **证据与文档**：更新 K11 状态、补 G4 evidence，纳入常规门禁。

## 非目标

- 不改事务边界（LLM 调用在事务外已满足，本次只做工程化保护）。
- 不使用 Resilience4j Spring Boot starter / 注解 AOP：只用 core 模块程序化装饰 `LlmPort`，避免与现有 `@RestController` 日志切面互相干扰。
- 不做"降模型"策略，只做上下文截断 + 明确提示。
- 不改鉴权、租户隔离与现有检索契约；tenantId 仍只取 principal。
- 不 push、不打 tag、不部署；合并需用户确认。

## 验收（WHEN-THEN / SHALL）

- **SHALL-1** 给定任意 LLM `call` 或 `stream`，usage SHALL 按 traceId 累加；流式 usage 从结束帧获取，首块后不重放语义不变。
- **SHALL-2** WHEN 请求结束 THEN `afterCompletion` SHALL 写一条 `token_usage_log`（traceId / tenantId / userId / prompt / completion / total），同一 traceId 幂等。
- **SHALL-3** WHEN 查询 token 日志 THEN 只返回 principal.tenantId 的记录；跨租户 traceId 返回空列表，不泄露存在性。
- **SHALL-4** WHEN 并发 LLM 调用超过上限 THEN SHALL 快速拒绝并返回 `RATE_LIMITED`（HTTP 429），不排队阻塞线程。
- **SHALL-5** WHEN 失败率超过阈值 THEN 熔断器 SHALL 进入 OPEN 并快速失败返回 `CIRCUIT_OPEN`（HTTP 503）；经过 open  duration 后允许探测请求，成功则关闭。
- **SHALL-6** WHEN 估算 prompt token 超过预算 THEN SHALL 截断 context（保留 system 与 question）并标记 `degraded=CONTEXT_TRUNCATED`；仍超预算则返回可见降级结果，不调用模型。
- **SHALL-7** WHEN 累计 usage 超过总预算 THEN 后续调用 SHALL 被拒绝并标记 `TOKEN_BUDGET`；Agent 既有原因码保持一致。
- **SHALL-8** WHEN 计量/熔断/降级本身失败 THEN SHALL 吞掉基础设施异常并记录 warn，不改变主流程语义；新增响应字段缺省时旧客户端仍能解析。
- **SHALL-9** 门禁：后端全量测试 + JaCoCo ≥90%；前端测试 / vue-tsc / vite build；lint staged/dupes 零 block；真实 HTTP 冒烟能看到 token 落库与拒绝原因。

## 任务类型与门禁裁剪

- type = Build-Change（L2）：G1 规格 → G2 方案 → G3 卡表 → 内环 → G4 → G4.5。
- 涉及新表、新端点、新响应字段与配置契约，冻结于 `contract.md` 后再开工。

## G1 决策记录

- **Q1 Token 落点**：新建 `token_usage_log`（不改 `api_call_log` 现有列与查询契约）。
- **Q2 降级可见性**：API 增 `degraded/reason` + 前端 ChatView 小提示。
- **Q3 韧性实现**：引入 Resilience4j 2.4.0 core 模块（用户选择，覆盖原“零新依赖”推荐）；程序化 Bulkhead + CircuitBreaker，不用 starter/注解 AOP。

## 依赖与风险

- 依赖现有 `TokenUsage`、`LlmPort`、`RetryingLlmPort`、`BudgetGuard`、`CallLogger` 与 MDC traceId；新增 Resilience4j 2.4.0 core 依赖。
- 风险：SSE 异步线程不共享 ThreadLocal，计量器必须按 traceId 聚合而不是 ThreadLocal（否则流式 token 丢失）。
- 风险：熔断阈值过低会误伤正常流量，默认值取宽松（50% 失败率 / 5 次最小调用 / 30s 开放），并全部配置化。
