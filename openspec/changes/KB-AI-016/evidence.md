# KB-AI-016 — G4 验证记录

- 实现提交：`c92e4de`（T2 MDC+AOP 统一接口日志）、`492dbba`（跳过异常处理器避免重复日志）
- 规格冻结：`69aef6f`（分支 `feat/KB-AI-016`，从 `dev@c41f239`）
- G4 tree：`5f17c7e973aa3018d885a62afd81e2e82b5c1973`
- 日期：2026-12-11
- 状态：G4 通过，待用户确认合并

## 1. 需求与现状

用户报告"当前操作页面，后端没有任何接口日志"，要求用 MDC + AOP 输出接口日志、核心执行链路、异常日志。定位结论：

| 层 | 修复前 | 缺口 |
|---|---|---|
| MDC | `TraceIdFilter` 写 `traceId`；常量已定义 `tenantId`/`userId` | 后两个常量从未 put，日志行看不到租户/用户 |
| 埋点 | `CallLogger` 手动埋在 4 个 use case（LLM/RETRIEVAL/TOOL） | 11 个 Controller 的 HTTP 入口/出口/异常零埋点 |
| 存储 | `api_call_log` 表 + `CallNode.HTTP` 枚举已就绪 | 枚举有 HTTP 但无人使用，日志不落库 |
| AOP | `spring-boot-starter-aspectj` 依赖已在 pom | 无任何 `@Aspect` |

## 2. 红灯 → 绿灯

| 阶段 | 命令 | 结果 |
|---|---|---|
| 红灯 | `mvn -Dtest=ApiLogAspectTest test` | EXIT=1；编译失败，`ApiLogAspect` 类不存在 |
| 绿灯（T2） | 同上（实现切面 + 装配 + logback 后） | EXIT=0；5 tests 全绿 |
| 回归（重复日志修复） | `mvn -Dtest=ApiLogAspectTest,DocumentControllerTest,KnowledgeBaseControllerTest test` | EXIT=0；5+2+2 全绿 |

## 3. 实现要点

- `ApiLogAspect`：`@Around("@within(...RestController)")` 环绕全部 Controller，输出 `status=OK/ERROR`、
  `durationMs`、`traceId`；异常时 ERROR 日志带异常类名与消息；复用 `CallLogger.record(CallNode.HTTP, …)` 落库。
- MDC：切面从 `SecurityContextHolder` 取 `AuthPrincipal`，put `tenantId`/`username`；finally 中 remove，
  避免线程复用串扰；非 web 上下文 `RequestInfo` 回退 `INTERNAL`。
- 敏感信息：切面**不读取** `joinPoint.getArgs()`，测试以 mock 验证 `getArgs()` 从未被调用。
- `logback-spring.xml`：pattern 追加 `[traceId,tenantId,user]` 三字段，使每一行日志都带链路标识。
- 重复日志修复：`@ExceptionHandler` 方法也在 Controller 类内、会被切面环绕；异常经 handler 处理后
  Spring MVC 再次进入该类方法，导致同请求记 ERROR + OK 两条。`shouldLog()` 基于方法上的
  `@ExceptionHandler` 注解跳过，保证一条请求一条 HTTP 日志。

## 4. 真实 HTTP 冒烟（独立 8081 实例 + 真实 PG）

用 `spring-boot:run` 起独立实例（不干扰用户 IDEA 的 8080 调试进程），连真实本地 PG。

请求序列与控制台日志：

```text
POST /api/auth/login                    HTTP 200
  [fd5184e…,,] API method=POST path=/api/auth/login status=OK durationMs=205
GET /api/knowledge-bases/kb-not-exist   HTTP 404
  [75e7bec…,t1,admin] API method=GET path=/api/knowledge-bases/kb-not-exist
      status=ERROR durationMs=3 error=KnowledgeBaseNotFoundException: 知识库不存在
GET /api/knowledge-bases                HTTP 200
  [7c4c427…,t1,admin] API method=GET path=/api/knowledge-bases status=OK durationMs=1
```

- 修复前：404 请求会额外记一条 `status=OK durationMs=2`（重复）；修复后仅一条 ERROR，重复消除。
- MDC 三字段：未登录时 `[traceId,,]`（无 principal），登录后 `[traceId,t1,admin]` 正确带租户/用户。
- 落表：`api_call_log` HTTP 记录随请求增长（探针实测 11 行，node=HTTP）。
- 未记录任何 password / token / 文件内容等敏感参数。

## 5. 门禁

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 后端全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 492dbba | EXIT=0；259 tests / 0 failures / 0 errors / 0 skipped |
| 覆盖率 | 同上（JaCoCo report） | 492dbba | 行覆盖率 1786/1980 = **90.2%**（较合并前 90.1% 提升） |
| 前端 | `npm test` + `vue-tsc --noEmit` + `vite build` | 492dbba | EXIT=0 |
| 静态门禁 | `dev_loop_lint.py --staged` | 492dbba | lint: clean, EXIT=0 |
| 重复代码 | `dev_loop_lint.py --dupes` | 492dbba | lint: clean, EXIT=0 |

## 6. 未覆盖 / 已知现象（如实记录）

- 用户 IDEA 的 8080 进程未重启，仍是旧代码；本次用独立 8081 实例验证，不干扰用户进程。
  用户重启 8080 后新日志机制即生效。
- `api_call_log` 落表在 H2 测试环境因无该表会 WARN（`CallLogger` 吞掉、不影响主流程）；
  真实 PG 有表，落表正常。
- 未 push、未打 tag、未部署；合并需用户单独确认。
