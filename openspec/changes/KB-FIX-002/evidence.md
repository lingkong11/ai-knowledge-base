# KB-FIX-002 — G4 验证记录

- 修复提交：`d991aec`（分支 `fix/KB-FIX-002`，从 `dev@64df905`）
- G4 tree：`5acfe5d503967f9e85c05ad468c6a1057a5a2799`
- 日期：2026-12-11
- 状态：G4 通过，待用户确认合并

## 1. 现象与根因证据（只读探针）

连接 `jdbc:postgresql://localhost:5432/knowledge_base`（PostgreSQL 16.16，用户 postgres/superuser），
执行前库内**仅 10 张 LangGraph checkpoint 表**，7 张业务表全部缺失：

```text
TABLES（修复前）:
  graphcheckpoint / graphthread / graph_checkpoint_blob / ...  （共 10 张 checkpoint 表）
COLS kb_user:            <MISSING TABLE>
COLS kb_tenant:          <MISSING TABLE>
COLS prompt_spec:        <MISSING TABLE>
COLS api_call_log:       <MISSING TABLE>
COLS knowledge_base:     <MISSING TABLE>
COLS document:           <MISSING TABLE>
COLS document_chunk:     <MISSING TABLE>
EXTENSION vector:        available, installed=null
```

根因链：零 JPA 实体 → `ddl-auto=update` 无效；唯一建表入口 `docs/docker/init.sql` 只在 compose
首次初始化时执行；本机直连 PG 从未执行 → 业务表全缺，登录链路首个访问 `kb_user` 即抛
`PSQLException: 关系 "kb_user" 不存在`。

## 2. 红灯 → 绿灯

| 阶段 | 命令 | 结果 |
|---|---|---|
| 红灯 | `mvn -Dtest=SchemaInitializationTest test` | EXIT=1；2 failures：`application.yml 应包含 spring.sql.init 配置段`、`classpath 资源不存在: /schema.sql` |
| 绿灯 | 同上（实现后） | EXIT=0；2 tests 全绿 |

## 3. 真实 PG 幂等建表（当前库补齐）

用 JDBC 执行与 classpath 完全相同的 `schema.sql`（18 条语句）两次：

```text
statements=18
PASS1 OK executed=18/18
PASS2 OK executed=18/18
TABLES AFTER MIGRATION:
  api_call_log / document / document_chunk / kb_bootstrap / kb_tenant / kb_user /
  knowledge_base / prompt_spec  + 原 10 张 checkpoint 表
```

结论：7 张业务表全部建立，连续两次执行 EXIT=0，幂等性成立。已安装 `vector` 扩展、hnsw 索引。

## 4. 真实 HTTP 全链路冒烟（运行中实例，8080）

| 步骤 | 请求 | 结果 |
|---|---|---|
| 注册 | `POST /api/auth/register` 新用户名 smoke* | HTTP 200；返回新 `userId` / 新 `tenantId=t-de0b3ac3…` / role=ADMIN / JWT |
| 登录 | `POST /api/auth/login` admin/Admin@123 | HTTP 200；t1 种子账号可登录（兼容） |
| 建库 | `POST /api/knowledge-bases` | HTTP 201；kbId 落库，tenantId = 注册租户 |
| 列表 | `GET /api/knowledge-bases` | HTTP 200；仅返回本租户 1 条 |
| 上传 | `POST /api/knowledge-bases/{kb}/documents` text/plain | HTTP 201；`status=COMPLETED`，`chunkCount=2` |
| 文档列表 | `GET /api/knowledge-bases/{kb}/documents` | HTTP 200；1 条 COMPLETED |
| 隔离 | t1 admin token 访问新租户 kbId | HTTP 404「知识库不存在」（跨租户不可见） |

结论：真实用户、租户隔离、建库、上传、切分、向量化、入库全部跑通。

## 5. 门禁

| 项 | 命令 | 结果 |
|---|---|---|
| 后端全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | EXIT=0；246 tests / 0 failures / 0 errors / 0 skipped |
| 覆盖率 | JaCoCo report | 行覆盖率 1737/1928 = **90.1%**（与修复前持平） |
| 前端 | `npm test` + `vue-tsc --noEmit` + `vite build` | EXIT=0 |
| 静态门禁 | `dev_loop_lint.py --staged` | lint: clean, EXIT=0 |

## 6. 未覆盖 / 已知现象（如实记录，不扩大本次范围）

- 当前 8080 进程是 IDEA 调试实例（classpath 为改动前 `target/classes`），尚未加载本次
  `application.yml` 的 `spring.sql.init` 配置。"启动自动建表"机制由配置 + 单测验证；
  当前库的补齐是通过执行同一份 schema.sql 完成的。用户重启应用后自动建表即生效。
- 运行中实例对 `POST /api/search` 与 `GET /api/conversation/sessions` 返回 Spring Security
  默认 `Basic realm="Realm"` 401（非本项目 JSON 401），而同一 token 对 `/api/knowledge-bases`
  等端点正常。项目仅有单一 SecurityFilterChain，本次未改鉴权代码，判定为运行实例既有现象，
  不在 KB-FIX-002 范围；如需排查另开 change。
- 检索命中未做真实性断言（需 queryVector 且运行实例上述 401）；RAG 检索链路沿用 KB-AI-002/003
  既有验证，本次不重复。
- 未 push、未打 tag、未部署；合并需用户单独确认。
