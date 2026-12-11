# 证据汇总 — KB-AI-006

- 变更: KB-AI-006
- G4 tree: 55a36fa
- 环境指纹: Java17.0.10/Maven3.9.6/Node22.23.4/npm10.9.9/PG16
- 复用来源: tree=f19f56a; env=Java17.0.10/Maven3.9.6/Node22.23.4/npm10.9.9; reused-from=T4 前端门禁
- 结论: G4 BLOCKED；真实 HTTP 冒烟跳过；G4.5 未执行

## 1. 状态与树

```text
type   : Build-Change(L2)
branch : feat/KB-AI-006
stage  : G4 BLOCKED
have   : T1/T2/T3a/T3b/T4 全部 in_review；后端全量 307 tests 全绿；Server 行覆盖 90.99%；前端 37 tests + 类型检查 + 构建全绿；lint --dupes clean；R1 已清除
missing: 真实 HTTP 冒烟（token 落库、429/503、degraded/reason 端到端响应）
```

- HEAD：`55a36fa7f484efa739f057739234f5cb64d294e6`
- 起点：`32a7752`（`dev`）
- 全量测试输入树：`55a36fa`
- 提交：规格 `96c8d12/5bccd75/cc678c0/0d92f0c/2d3508a`；T1 `672279e/c012fd3`；T2 `869e937/3ba2092`；T3a/b `489366b/57c059e/5ef6ebb`；T4 `f19f56a/b66b6f1`；R1 修复 `55a36fa`

## 2. G4 门禁结果

| 门禁项 | 命令 | tree | 结果 |
|---|---|---|---|
| 后端全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test > server/target/kb-ai-006-full-test.log 2>&1` | `55a36fa` | EXIT=0；307 tests / 0 failures / 0 errors / 0 skipped |
| JaCoCo 覆盖率 | `python` 读取 `server/target/site/jacoco/jacoco.xml` | `55a36fa` | EXIT=0；2142/2354=90.99%，达到 Server ≥90% |
| analyze/lint | `python dev_loop_lint.py --root E:/workspace/ai-knowledge-base --dupes` | `55a36fa` | EXIT=0；`lint: clean` |
| 前端测试 | `npm --prefix client test` | `f19f56a` | EXIT=0；37/37；复用 T4 |
| 前端类型检查与构建 | `vue-tsc --noEmit && vite build` | `f19f56a` | EXIT=0；复用 T4 |

- JaCoCo 分包：`agent 93.53%`、`conversation 91.96%`、`evaluation 96.63%`、`identity 96.43%`、`knowledge 87.30%`、`modelgateway 85.14%`、`retrieval 84.81%`、`shared 97.15%`。按 Server 模块口径达标；低覆盖集中在既有 provider/SQL builder，本 change 未扩测。
- 首次全量测试因 `ConversationStreamTest` 的 `stream()` stub 失败（R1），修复于 `55a36fa` 后重跑绿。

## 3. 契约对齐

| 契约项 | 落点 | 单测证据 | HTTP 冒烟 |
|---|---|---|---|
| `token_usage_log` 与 `(tenant_id, trace_id)` 唯一索引 | `schema.sql:122-136` | `JdbcTokenUsageStoreTest` 绿 | 未完成 |
| `GET /api/logs/tokens?traceId=` 租户隔离 | `TokenUsageController.java:31-39` | 跨租户返回 `[]` 已断言 | 未完成 |
| 429 `RATE_LIMITED` / 503 `CIRCUIT_OPEN` | `ResilienceLlmPort`、`GlobalExceptionHandler` | 对应测试类绿 | 未完成 |
| `DoneDto.degraded/reason` | `ChatDtos`、`ConversationController.java:82-87` | `DoneDtoContractTest` 绿 | 未完成 |
| `RagAnswer.degraded/reason` | `RagAnswer`、`RagQueryUseCase` | `RagBudgetTest` 绿 | 未完成 |
| 前端“已降级：<reason>” | `answer-accumulator.ts`、`ChatView.vue` | 3 条新增前端测试绿 | 未完成 |

偏差：`JdbcTokenUsageStore` 用 `INSERT ... SELECT ... WHERE NOT EXISTS` + 唯一索引 + `DuplicateKeyException` 兜底替代 PG `ON CONFLICT DO NOTHING`；PG 语义等价，真实 PG 幂等冒烟未完成。

## 4. 红账本

| id | 现象 | 根因 | 责任卡 | 状态 |
|---|---|---|---|---|
| R1 | `ConversationStreamTest` 2 errors：`Only void methods can doNothing()` | T3b 将 `stream()` 改为返回 `StreamResult`，旧 stub 仍用 `doNothing()` / 返回 null 的 `doAnswer()` | T3b | 已清除：`55a36fa`，定向与全量均绿 |

## 5. 提交与合并记录

- 合并记录：未执行；拟合并 55a36fa tree 55a36fa（仅记录来源，未发生 merge commit）。
- G4.5：未授权、未执行。没有归档、没有 `--no-ff` 合并回 `dev`。
- 安全边界：未 push、未打 tag、未部署、未改动既有 PostgreSQL 数据或配置。

## 6. HTTP 冒烟阻塞

目标：注册用户 → `GET /api/conversation/stream` → 从 `X-Trace-Id` 取 traceId → `GET /api/logs/tokens?traceId=` 返回 token 记录；再构造预算降级看到 `degraded/reason`，构造限流/熔断看到 429/503。

已尝试：

1. 本机 5432 空密码 → `PSQLException: The server requested SCRAM-based authentication, but no password was provided.`
2. `POSTGRES_PASSWORD=postgres` → `password authentication failed for user "postgres"`。
3. Docker → `failed to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine`。
4. 临时 trust 集群 → `F:/WorkBuddy/kb-ai-006-smoke/pgdata` 初始化成功；前台启动 `postgres.exe` 被拒：`Execution of PostgreSQL by a user with administrative permissions is not permitted.`

用户决策：

```text
gate: G4-HTTP-skip | by: 用户 | channel: WorkBuddy 问答 | at: 2026-12-11
quote: 跳过 HTTP 冒烟
scope: 记录阻塞；T5 保持未完成；G4 不通过；不合并
```

补跑条件：提供本机 `postgres` 密码，或明确授权临时修改 `pg_hba.conf` 信任 `127.0.0.1`（备份后恢复）；补跑后更新本文件第 2/3/5/6 节，再请求合并确认。
