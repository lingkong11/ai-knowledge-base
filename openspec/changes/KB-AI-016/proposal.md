# KB-AI-016 — MDC + AOP 统一接口日志、链路与异常

- 类型：Build-Change（L2，跨 shared / 全部 interfaces；新增横切能力，不改业务契约）
- 日期：2026-12-11
- 状态：G1/G2/G3 已确认（用户 2026-12-11 指令 + 三项决策），内环中
- 分支：`feat/KB-AI-016`（从 dev@c41f239）

## 现象

用户操作前端页面时，后端控制台**没有任何接口日志**：看不到请求方法、路径、耗时、成功/失败；
`api_call_log` 表也只有 LLM/RETRIEVAL/TOOL 四类 INTERNAL 埋点，11 个 Controller 的 HTTP 入口零记录。

## 根因

- MDC 基础设施已就绪：`TraceIdFilter` 写 `traceId`，`BusinessConstants` 已定义 `tenantId`/`userId` 常量，
  但这两个常量**从未 put 到 MDC**。
- `CallLogger` 已具备落表能力，`CallNode.HTTP` 枚举已存在，但没有任何组件为 HTTP 层调用它。
- `spring-boot-starter-aspectj` 依赖已在 pom，但项目零 `@Aspect`。

## 目标

1. 新增 AOP 环绕切面，拦截所有 `@RestController` 方法，统一输出：
   - **接口日志**：HTTP 方法、路径、耗时、成功/失败、异常类型（slf4j 控制台）；
   - **链路字段**：MDC 写入 `traceId`（已有）、`tenantId`、`userId`（新增），logback pattern 输出；
   - **异常日志**：异常时 `log.error` 记录 traceId + 异常类型/消息，重新抛出交原 `@ExceptionHandler`。
2. 复用 `CallLogger` 以 `CallNode.HTTP` 落 `api_call_log` 表；日志失败被吞，不改变主流程行为。
3. 敏感信息不记录：不输出请求体、password、token、文件内容；只记录方法/路径/状态/耗时。

## 非目标

- 不改任何业务接口契约、domain 模型、前端、鉴权规则。
- 不改现有 4 个 use case 的 LLM/RETRIEVAL/TOOL 手动埋点。
- 不改 SSE 异步分发链路（TraceIdFilter 已覆盖，本次不碰）。
- 不 push、不打 tag；合并需用户确认。

## 验收

- 失败测试先红：无切面时 `ApiLogAspect` 类不存在、`MDC tenantId/userId` 未写入。
- 实现后定向测试：
  - 成功调用 → `CallLogger.record` 收到 `CallNode.HTTP` + method + path + duration + success；
  - 异常调用 → error 类型入参 + 日志 ERROR + 异常原样抛出；
  - MDC 在调用中可见 `tenantId`/`userId`，退出后清理；
  - 不记录敏感参数与请求体。
- 后端全量测试 green，JaCoCo ≥90.1%；前端门禁；lint staged/dupes 零 block。
- 真实 HTTP：操作一个接口后控制台出现带 traceId 的日志行，且 `api_call_log` 有对应 HTTP 记录。

## SHALL 行为

- WHEN 任意 `@RestController` 方法被调用 THEN 切面 SHALL 记录一条 HTTP 接口日志（控制台 + 表）。
- WHEN principal 存在 THEN 切面 SHALL 把 tenantId/userId 写入 MDC，并在 finally 清理。
- WHEN 方法抛异常 THEN 切面 SHALL 记录 ERROR 日志与失败调用记录，并原样抛出异常。
- WHEN 日志写入失败 THEN SHALL 吞掉日志异常，主流程不受影响。
- WHEN 请求含 password/token/文件 THEN 日志 SHALL NOT 包含其明文内容。
