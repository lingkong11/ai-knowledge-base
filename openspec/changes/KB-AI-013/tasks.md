# KB-AI-013 — 任务卡

## T1 traceId 与 MDC

- 红灯：`TraceIdFilterTest`（生成/透传/响应头/MDC 清理/异步分发复用）、`CallNodeTest`。
- 实现：`shared/domain/CallNode`、`shared/infrastructure/TraceIdFilter`。
- 绿灯：定向测试；提交。

## T2 调用日志落库与四类打点

- 红灯：`CallLoggerTest`（成功/失败计时、tenant/user 从 MDC、写失败吞异常）、
  `JdbcCallLogStoreTest`（H2 增删查、租户隔离）、`CallPointInstrumentationTest`（四类节点打点）。
- 实现：`shared/domain/CallLog`、`CallLogStore`；`shared/application/CallLogger`；
  `shared/infrastructure/JdbcCallLogStore`、`ObservabilityConfig`；
  `HybridRetrievalUseCase` / `ChatUseCase` / `RagQueryUseCase` / `ToolCallUseCase`
  加可选 `CallLogger`（保留旧构造器）；`docs/docker/init.sql` 加 DDL。
- 绿灯：定向测试 + 影响面（既有用例测试）；提交。

## T3 查询端点

- 红灯：`CallLogControllerTest`（缺参 400、跨租户空、按时间升序、需鉴权）。
- 实现：`shared/interfaces/CallLogController`、`SecurityConfig` 放行不变（端点需鉴权）。
- 绿灯：定向测试；提交。

## G4 收口

- 全量 mvn test（EXIT=0，用户本机或授权环境）。
- domain import JDK-only、lint staged/dupes 干净、api-verify 留档。
- 本地 `--no-ff` 合并 `dev`；不 push、不 tag。
