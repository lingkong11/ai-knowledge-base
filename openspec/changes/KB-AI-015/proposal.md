# KB-AI-015 — 真实用户注册与知识库全链路

## 状态

type: Build-Change（L2；跨 identity / knowledge / client，改鉴权放行清单与数据边界）
branch: `feat/KB-AI-015`（从 dev@a65881f）
stage: G1/G2/G3 已确认；规格冻结，进入 T1 内环

## 授权

用户 2026-12-11 指令：「目前系统中需要增加用户注册，登录，目的要有真实用户，以及实现文档数据的租户间隔离；要能够真实创建知识库，上传文档，切分，向量化，入库 等正常的操作流程」。

G1 确认记录：
- gate: G1 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 10:07+08:00
- quote: 「独立新租户（推荐）」「本地磁盘（推荐）」「同步入库（推荐）」「确认，含前端（推荐）」
- scope: KB-AI-015 T1 注册+租户、T2 知识库、T3 上传入库、T4 前端；接受 Q1–Q3 推荐默认值。
- 未授权 push、tag、合并、发布；合并仍按 G4.5 单独确认。

G2/G3 确认记录：
- gate: G2 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 10:15+08:00
- quote: 「确认，进入 G3」 | scope: design.md 的选型、模块边界、状态/错误、测试策略、风险与回滚。
- gate: G3 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 10:15+08:00
- quote: 「确认，开工 T1」 | scope: tasks.md 的 T1–T4 拆分与 G4 收口；授权进入 T1 内环。

## 现状证据（file:line）

- 登录已有：`AuthController.java:26` 仅 `POST /api/auth/login`；`LoginUseCase.java:28` 校验口令签 JWT；`SecurityConfig.java:30` 只放行 health/login。
- 注册缺失：`UserStore.java:6` 只有 `findByUsername`；`JdbcUserStore.java:19` 只读；用户只能靠 `docs/docker/init.sql:71-76` 的种子账号。
- KB/文档 HTTP 缺失：`knowledge/` 下只有 `IngestUseCase` 与 `IngestCli.java:26`（命令行传 tenantId/kbId），无 controller、无 store 端口。
- 前端是静态原型：`KnowledgeView.vue:5-15` 与 `DocumentsView.vue:7-13` 写死数组；`DocumentsView.vue:31` 自述“后端上传端点待接入”；`client/api/client.ts` 无 auth/kb/document 方法；`stores/session.ts` 无 token。
- 解析路径有坑：`TikaTextParser.java:28` 有 `parse(byte[])`，但 `IngestCli.java:55` 传的是 `Files.readString(...)` 文本；上传 PDF/DOCX 若走旧路径会按 UTF-8 重编码，丢真实文档结构。
- 隔离基础已有：`init.sql:16/27/40` 三表均有 `tenant_id`；`PgVectorSqlBuilder` / `Bm25SqlBuilder` 已做 SQL 下推；`TenantResolver.java:20` 只认 principal。新端点必须沿用，不能信请求体 tenantId。

## 范围

- **T1 真实注册与租户开通**：`PasswordVerifier` 增加 hash 能力；`RegisterUseCase`；`UserStore.save/existsByUsername`；`TenantStore/JdbcTenantStore`；`POST /api/auth/register` 自动签发 JWT；`SecurityConfig` 放行；H2 测试。
- **T2 知识库 CRUD 与租户隔离**：`KnowledgeBase` 领域 + `KnowledgeBaseStore/JdbcKnowledgeBaseStore`；`CreateKnowledgeBaseUseCase` / `ListKnowledgeBaseUseCase`；`POST/GET /api/knowledge-bases`；所有查询带 `tenant_id`；跨租户 id 返回 404。
- **T3 文档上传→解析→切片→向量化→入库**：`DocumentStore/JdbcDocumentStore`；本地文件存储（`object_key` 相对路径）；multipart 上传端点；用 `TikaTextParser.parse(byte[])` 取文本，复用 `IngestUseCase` + `EmbeddingPortFactory` + `PgVectorChunkStore`；document 状态 PENDING→COMPLETED/FAILED；列表端点。
- **T4 前端真实接线**：登录/注册页与路由守卫；api client 注入 Authorization；`KnowledgeView` 真实列表/新建；`DocumentsView` 按 kbId 上传/列表/状态；node:test 纯逻辑 + vue-tsc + vite build。

## 非目标

- 不做邀请码 / 加入已有租户（注册默认独立新租户，开放决策 Q1）。
- 不做 MinIO 适配器（开放决策 Q2，默认本地磁盘）。
- 不做异步任务队列 / 进度轮询（默认同步入库，开放决策 Q3）。
- 不改检索 / RAG / Agent 内部契约；不改 KB-AI-006 / 008 路线图。
- 不 push、不打 tag、不部署、不接真实 PG / key（真实库联调另列）。

## 验收（SHALL）

- **SHALL-1** 给定合法 username/password，`POST /api/auth/register` 创建 `kb_tenant` 与 `kb_user`（ADMIN），返回与登录同形 JWT；重复用户名 409，弱口令/非法用户名 400；无需 token。
- **SHALL-2** 注册用户凭返回 token 可访问受保护端点；无 token 401；JWT 的 tenantId 与注册租户一致。
- **SHALL-3** 登录仍兼容 `init.sql` 种子用户 admin/member；既有 `LoginUseCase` 测试不回归。
- **SHALL-4** 登录用户可创建、列出、打开自己的知识库；GET 列表只返回 principal.tenantId 的行。
- **SHALL-5** 用户 A 用用户 B 的 kbId 创建/列举文档，或请求 B 的 KB 详情，均返回 404（不泄露存在性）；请求体/查询里的 tenantId 被忽略。
- **SHALL-6** 上传 PDF/DOCX/TXT/MD 后，document 状态 COMPLETED，`document_chunk` 有 >0 行且 embedding 非空；切片数等于分块策略产出数；上传失败文档状态 FAILED 且 error 非空。
- **SHALL-7** 同一租户同一 KB 重复上传产生两条独立 document 记录；切片幂等键仍为 `(doc_id, chunk_index)`。
- **SHALL-8** 前端可完成注册→登录→建 KB→上传文档→看到 COMPLETED 与切片数；token 存 localStorage，每个 API 请求带 Bearer。
- **SHALL-9** 后端全量测试、vue-tsc、vite build、lint staged/dupes 全绿；domain 层零 Spring/SDK import。

## 开放决策（G1 确认时一并回答）

- **Q1 注册租户模型**：推荐每个注册用户独立新租户并成为 ADMIN；备选加入已有租户（需邀请码/审批，扩大范围）。
- **Q2 文件存储**：推荐本地磁盘 `<upload-dir>/<tenantId>/<kbId>/<docId>/<fileName>`（环境变量 `KNOWLEDGE_UPLOAD_DIR`，默认 `./uploads`，gitignore）；备选 MinIO（当前无 Docker daemon，无法端到端验证）。
- **Q3 入库时序**：推荐同步入库，响应直接带 status/chunkCount；备选异步 + 状态轮询（需任务表/线程，范围扩大）。
- **Q4 前端范围**：推荐本次一起做（T4）；备选后端先行、前端另开 change。

## 依赖与风险

- 现有 `EmbeddingPortFactory` / `MockEmbedAdapter` / `DashScopeEmbedAdapter`；默认 mock 可离线跑通。
- 现有 `PgVectorChunkStore` 以 `(doc_id, chunk_index)` 幂等；`document` 表已含 `object_key/status/error`。
- H2 无法执行 vector 列与 hnsw 索引；T3 的存储断言用 Mockito + SQL 字符串核验，真实 pgvector 联调列为未覆盖。
