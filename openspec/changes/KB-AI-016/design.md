# KB-AI-016 — 设计

## 选型

- **切面**：`@Aspect @Component ApiLogAspect`，`@Around("@within(org.springframework.web.bind.annotation.RestController)")`。
  用 `@within` 而非URL匹配，覆盖全部 Controller 且不依赖具体路径。
- **MDC**：复用 `BusinessConstants.MDC_*` 常量；切面在 proceed 前 put `tenantId`/`userId`（从 SecurityContext 的 AuthPrincipal），
  finally 清理；`traceId` 由 `TraceIdFilter` 负责（HIGHEST_PRECEDENCE，先于切面）。
- **控制台输出**：新增 `logback-spring.xml`，pattern 追加 `[%X{traceId},%X{tenantId},%X{userId}]`；
  切面自身用 `log.info`/`log.error` 输出 `API method=... path=... status=... durationMs=...`。
- **落表**：复用 `CallLogger.record(CallNode.HTTP, method, path, durationMs, success, error)`，
  其内部已有 try/catch 吞异常，保证主流程不受影响。

## 模块边界

| 文件 | 职责 |
|---|---|
| `shared/infrastructure/ApiLogAspect.java`（新增） | 环绕切面：MDC 写入/清理、控制台日志、调用 CallLogger |
| `shared/infrastructure/ObservabilityConfig.java`（改） | 装配 `ApiLogAspect` Bean |
| `server/src/main/resources/logback-spring.xml`（新增） | pattern 带 MDC 三字段 |
| `shared/infrastructure/ApiLogAspectTest.java`（新增，测试） | 成功/异常/MDC/敏感信息断言 |

## 关键决策

- **path 取值**：用 `HttpServletRequest.getRequestURI()`（不含 query string，避免敏感参数入日志）；
  通过 `RequestContextHolder.currentRequestAttributes()` 获取，非 web 上下文回退到 `joinPoint` 签名。
- **method 取值**：`request.getMethod()`；无 request 时用 `"INTERNAL"`。
- **敏感信息**：只记录 method/path/status/duration，**不记录** joinPoint args、返回值、请求体。
- **异常传播**：切面 catch `Throwable` 记录后 `throw` 原样抛出，交 Controller 的 `@ExceptionHandler` 处理，
  保证 HTTP 状态码不变（回归 SecurityAccessTest / DocumentControllerTest）。
- **日志失败隔离**：`CallLogger` 已吞 RuntimeException；控制台日志本身不会抛；切面 finally 内清理 MDC 无副作用。

## 状态与错误

- 无新状态、无新错误码。异常日志的错误类型取 `Throwable.getClass().getSimpleName()`，与 `CallLogger` 一致。

## 测试策略

- 单元测试 `ApiLogAspectTest`：直接构造切面，用 Mockito `ProceedingJoinPoint` 驱动：
  - 成功路径：verify `callLogger.record` 参数（HTTP/method/path/success=true）；
  - 异常路径：verify `callLogger.record` success=false + error 类型，且 `proceed` 抛出的异常原样传出；
  - MDC：proceed 内断言 `MDC.get(MDC_TENANT_ID)`/`MDC.get(MDC_USER_ID)` 有值，退出后为 null；
  - 无 request 上下文：method 回退 INTERNAL，不抛异常。
- 影响面：SecurityAccessTest、DocumentControllerTest、KnowledgeBaseControllerTest（异常状态码不回退）。
- 覆盖率：新增切面类行覆盖 ≥90%（定向），仓库整体 ≥90.1%。

## 风险与回滚

- 风险：切面拦截所有 Controller，若 MDC 清理遗漏会串号 → finally 强制清理 + 单测断言。
- 风险：logback pattern 变更影响日志解析 → 只追加 MDC 字段，不改级别与结构。
- 回滚：删除切面 Bean 与 logback-spring.xml，`git revert` 对应 commit。
