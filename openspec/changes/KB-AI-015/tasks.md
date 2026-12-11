# KB-AI-015 卡表

> 每卡统一按 develop-loop-skill 内环执行：测试先行 → 实现 → 定向+影响面测试 → analyze → lint staged 零 block → 一卡一 commit → in_review。门禁与确认记录见 `proposal.md`，契约见 `contract.md`，方案见 `design.md`。

## T1 真实注册与租户开通

- Change / Spec: KB-AI-015 / contract.md §1 §2 §3 §4 §5 §7
- 目标：`POST /api/auth/register` 创建独立租户与 ADMIN 用户，自动签发 JWT；登录兼容种子用户。
- 范围：`identity/**`、`shared/infrastructure/SecurityConfig.java`、`shared/domain/BusinessConstants.java`、`docs/docker/init.sql`（仅必要约束）、对应 test。
- 不做：邀请码/加入已有租户、改密、刷新令牌、前端。
- 测试先行（红灯）：`RegisterUseCaseTest`（成功/重名/弱口令/空用户名）、`JdbcUserStoreSaveTest`（H2 存查）、`AuthControllerRegisterTest`（MockMvc 200/400/409、无需 token）、`PasswordVerifierEncodeTest`（BCrypt 往返）。
- 实现要点：`PasswordVerifier` 加 `encode`；`UserStore` 加 `save/existsByUsername`；新增 `TenantStore` 与 `JdbcTenantStore`；`RegisterUseCase` 先校验再查重，先建租户再建用户；重名异常映射 409；`SecurityConfig` permit `/api/auth/register`。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='RegisterUseCaseTest,JdbcUserStoreSaveTest,AuthControllerRegisterTest,PasswordVerifierEncodeTest,LoginUseCaseTest' test` exit 0；lint staged 零 block。
- DoD：红灯→绿灯证据齐；契约 §1/§2/§3/§5 对齐；commit `feat(KB-AI-015): T1 注册开租户并签发 JWT`。
- 依赖：无（基于 dev@a65881f）。

## T2 知识库 CRUD 与租户隔离

- Change / Spec: KB-AI-015 / contract.md §1 §2 §3 §5
- 目标：登录用户可创建/列出/打开自己的知识库，跨租户 kbId 返回 404。
- 范围：`knowledge/domain/KnowledgeBase.java`、`KnowledgeBaseStatus.java`、`KnowledgeBaseStore.java`、`application/CreateKnowledgeBaseUseCase.java`、`ListKnowledgeBaseUseCase.java`、`infrastructure/JdbcKnowledgeBaseStore.java`、`interfaces/KnowledgeBaseController.java`、`KnowledgeBaseDtos.java`、对应 test。
- 不做：文档上传（T3）、前端（T4）、KB 更新/删除。
- 测试先行（红灯）：`JdbcKnowledgeBaseStoreTest`（H2 按 tenantId 过滤、跨租户 findById 为空）、`CreateKnowledgeBaseUseCaseTest`（默认 chunkSize/overlap、非法参数拒绝）、`KnowledgeBaseControllerTest`（两个 JWT 交叉访问 → 404、列表只含本租户）。
- 实现要点：tenantId 只取 `TenantResolver.requirePrincipal()`；`findById(id, tenantId)` / `listByTenant(tenantId)` 必须带 WHERE；字段校验 name 1–100、description ≤500、chunkSize 200–4000、overlap < chunkSize。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='JdbcKnowledgeBaseStoreTest,CreateKnowledgeBaseUseCaseTest,KnowledgeBaseControllerTest' test` exit 0；lint staged 零 block。
- DoD：红灯→绿灯证据齐；契约 §1/§2 对齐；commit `feat(KB-AI-015): T2 知识库创建与租户隔离`。
- 依赖：T1（需要注册/登录拿到 JWT）。

## T3 文档上传、解析、切片、向量化、入库

- Change / Spec: KB-AI-015 / contract.md §1 §2 §4 §5 §6 §7、design.md §1 §3
- 目标：multipart 上传真实文件，同步完成解析→分块→Embedding→pgvector 落库；状态与错误可见。
- 范围：`knowledge/domain/DocumentStatus.java`、`DocumentRecord.java`、`DocumentStore.java`、`application/UploadDocumentUseCase.java`、`ListDocumentsUseCase.java`、`infrastructure/JdbcDocumentStore.java`、`LocalFileStore.java`、`interfaces/DocumentController.java`、`DocumentDtos.java`、`application.yml`、`../.gitignore`、对应 test。
- 不做：MinIO、异步队列/轮询、断点续传、文档删除/预览。
- 测试先行（红灯）：`UploadDocumentUseCaseTest`（mock parser/embed/store，断言调用顺序、chunkCount、失败时 status=FAILED+error）、`LocalFileStoreTest`（路径穿越拒绝、objectKey 结构）、`DocumentControllerTest`（multipart 201 COMPLETED/FAILED、跨租户 kbId 404、非法类型 400）、`TikaTextParserByteTest`（文本/MD 字节）。
- 实现要点：先校验 kb 属于当前租户；服务端生成 docId 与 objectKey；文件写本地后再插 document(PENDING)；用 `TikaTextParser.parse(byte[])` 取文本构造 `ParsedDocument`；复用 `IngestUseCase` 与 `EmbeddingPortFactory`；成功后 update COMPLETED+chunkCount，异常 update FAILED+error；100MB 上限；状态值走枚举。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='UploadDocumentUseCaseTest,LocalFileStoreTest,DocumentControllerTest,TikaTextParserByteTest,ListDocumentsUseCaseTest' test` exit 0；lint staged 零 block。
- DoD：红灯→绿灯证据齐；契约 §4/§5/§7 对齐；commit `feat(KB-AI-015): T3 文档上传入库全链路`。
- 依赖：T2（需要 KnowledgeBase 与 tenant 约束）。

## T4 前端注册登录、知识库与文档真实接线

- Change / Spec: KB-AI-015 / contract.md §1 §6、design.md §1
- 目标：用户可在界面完成注册→登录→建 KB→上传文档→看到状态与切片数。
- 范围：`client/src/views/AuthView.vue`、`router.ts`、`api/client.ts`、`api/types.ts`、`stores/auth.ts`、`views/KnowledgeView.vue`、`views/DocumentsView.vue`、`client/tests/*.test.ts`。
- 不做：来源卡片、聊天页改版、主题改版、真实浏览器截图（无 PG/key）。
- 测试先行（红灯）：`client/tests/auth.test.ts`（token 读写/清除、`authHeader` 生成）、`client/tests/kb-api.test.ts`（请求体字段与 URL）、`client/tests/doc-api.test.ts`（FormData 字段名 `file`）。
- 实现要点：token 存 `kb.token`；`api/client.ts` 的 get/post/multipart 统一带 Bearer；新增 `/login`、`/register` 路由与守门；`KnowledgeView` 调真实列表/新建；`DocumentsView` 从 query 取 kbId，上传后刷新列表。
- 验证命令：`cd client && npm test && npx vue-tsc --noEmit && npx vite build` exit 0；lint staged 零 block。
- DoD：红灯→绿灯证据齐；契约 §6 对齐；commit `feat(KB-AI-015): T4 前端真实注册登录与上传接线`。
- 依赖：T1/T2/T3 端点冻结（契约已冻结，可与 T3 并行但建议串行集成）。

## G4 收口

- 全量后端测试、前端测试/类型检查/构建、domain import 检查、lint staged+dupes、契约逐字段对齐。
- 覆盖率：报告每模块实际行覆盖率；<90% 先补测试或评审排除项。
- 证据汇总 `evidence.md`：tree、环境指纹、测试输入、退出码、覆盖率、未覆盖项（真实 PG/pgvector、MinIO、真实浏览器联调）。
- 本地 `--no-ff` 合并回 `dev` 前单独取得用户确认；不 push、不打 tag。
