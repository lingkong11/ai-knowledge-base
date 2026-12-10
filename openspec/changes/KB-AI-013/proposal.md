# KB-AI-013 — 接口调用日志链路

## 状态

type: Build-Feature（L2，新增 shared observability 能力，横切 HTTP 与四类业务节点）
branch: `feat/KB-AI-013`（待从 KB-AI-012 分支点开出）
stage: G1 规格冻结，待 G2/G3

## 授权

用户 2026-12-10 指令「接口调用日志缺失，执行链路难以跟踪定位，请补充日志链路」。

## 范围

- T1 traceId 与 MDC：`TraceIdFilter` 生成/透传 `X-Trace-Id`，写入 SLF4J MDC，响应回写同一 traceId；异步 SSE 线程继承 MDC。
- T2 调用日志落库：`api_call_log` 表（traceId / tenantId / userId / node / method / path / status / durationMs / success / errorCode / createdAt）；HTTP 入站、检索、LLM、工具调用四类节点打点。
- T3 查询端点：`GET /api/logs?traceId=...` 返回同一链路按时间排序的节点，供定位。

## 非目标

- 不做分布式追踪（OpenTelemetry / Zipkin / Jaeger 接入）；traceId 仅单机链路内有效。
- 不做日志采样率、异步批量刷盘、ELK 采集；本 change 只落库 + 查询。
- 不记请求体、响应体、Prompt 正文、密钥与 token；只记元数据。
- 不改业务返回契约；日志失败不影响主流程。

## 验收（SHALL）

- **SHALL-1** 任意 `/api/**` 请求有响应头 `X-Trace-Id`；无入站 header 时生成 32 位十六进制，有则原样透传。
- **SHALL-2** 一次请求中 HTTP 入站、检索、LLM、工具调用四个节点产生的日志共享同一 traceId。
- **SHALL-3** `api_call_log` 记录 tenantId（来自 principal）与节点耗时；失败节点记错误码但不含异常堆栈与正文。
- **SHALL-4** `GET /api/logs?traceId=<id>` 返回该链路全部节点，按 createdAt 升序；无 traceId 返回 400；跨租户查询返回空列表。
- **SHALL-5** SSE 异步分发的日志仍带同一 traceId；日志写入异常被吞掉，主请求不受影响。

## 依赖

- KB-AI-011 的 `TenantResolver` / `AuthPrincipal` / 鉴权过滤器。
- 既有 SLF4J 日志配置；Spring Boot 4.2 `@ConfigurationProperties`。
