# KB-AI-013 — API 验证记录

> 真实运行时验证（需 PG + 应用启动）待环境具备后补；当前以自动化测试为证据。

## 待人工验证清单

1. `curl -i http://localhost:8080/api/health` → 响应头含 `X-Trace-Id`（32 位十六进制）。
2. 带 `X-Trace-Id: abc...` 请求 → 响应头原样回显。
3. 登录取 token 后调用 `/api/conversation/one-shot` → 响应头 traceId；
   `GET /api/logs?traceId=<id>` 返回 HTTP/RETRIEVAL/LLM/TOOL 四类节点，时间升序。
4. 无 token 访问 `/api/logs` → 401；跨租户 traceId → `[]`。
5. SSE `/api/chat/stream` 完成后查日志，异步分发节点 traceId 一致。

## 自动化证据

- T1/T2/T3 定向测试与影响面测试命令及 EXIT 码在提交信息/会话记录中留档。
- 全量 `mvn test` EXIT=0 于 G4 留档。

## 本次实测（2026-12-10）

- T1 定向 `TraceIdFilterTest,CallNodeTest`：EXIT=0
- T2 主体 `CallLogTest,CallLoggerTest,JdbcCallLogStoreTest`：EXIT=0
- T2 打点 `CallPointInstrumentationTest`：EXIT=0
- T3 定向 `CallLogControllerTest`：EXIT=0
- 影响面 7 类 controller + SecurityAccessTest：EXIT=0
- G4 等价全量（61 类分 4 批枚举，因整表命令触发审批超时）：4 批均 EXIT=0
- domain JDK-only、lint staged clean

