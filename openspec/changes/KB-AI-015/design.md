# KB-AI-015 设计

## 1. 选型与模块边界

- **注册模型**：每个注册用户独立新建 `kb_tenant`，自己成为该租户 `ADMIN`；不做邀请码/加入已有租户（G1 Q1 已定）。
- **文件存储**：本地磁盘 `KNOWLEDGE_UPLOAD_DIR`（默认 `./uploads`，gitignore），`objectKey = <tenantId>/<kbId>/<docId>/<safeFileName>`；不引入 MinIO 适配器（G1 Q2 已定）。
- **入库时序**：同步。上传请求内完成解析→切片→向量化→落库，响应带最终 `status` 与 `chunkCount`（G1 Q3 已定）。
- **解析桥接**：上传端点先用 `TikaTextParser.parse(byte[])` 从原始字节取文本，再构造 `ParsedDocument(rawText=text)` 交给既有 `IngestUseCase`。
  - 为什么：**不改 `TextParser` / `ParsedDocument` 契约**，domain 保持零依赖；`IngestUseCase` 再解析纯文本是幂等的，成本可忽略。旧 `IngestCli` 传 `Files.readString` 的路径仅用于命令行文本入库，不用于 HTTP 上传。
- **依赖方向**：`interfaces → application → domain ← infrastructure`。新增 store 端口放 domain，JDBC 实现放 infrastructure；前端只调 HTTP，不共享后端类型。

## 2. 按卡文件清单

| 卡 | 主要新增/修改文件 |
|---|---|
| T1 | `identity/domain/PasswordVerifier.java`（加 `encode`）、`RegisterUseCase.java`、`TenantStore.java`、`identity/infrastructure/JdbcTenantStore.java`、`JdbcUserStore.java`（加 save/exists）、`AuthController.java`、`AuthDtos.java`、`SecurityConfig.java`、`docs/docker/init.sql`（如需唯一约束）、对应 test |
| T2 | `knowledge/domain/KnowledgeBase.java`、`KnowledgeBaseStatus.java`、`KnowledgeBaseStore.java`、`application/CreateKnowledgeBaseUseCase.java`、`ListKnowledgeBaseUseCase.java`、`infrastructure/JdbcKnowledgeBaseStore.java`、`interfaces/KnowledgeBaseController.java`、`KnowledgeBaseDtos.java`、对应 test |
| T3 | `knowledge/domain/DocumentStatus.java`、`DocumentRecord.java`、`DocumentStore.java`、`application/UploadDocumentUseCase.java`、`ListDocumentsUseCase.java`、`infrastructure/JdbcDocumentStore.java`、`LocalFileStore.java`、`interfaces/DocumentController.java`、`DocumentDtos.java`、`application.yml`（upload-dir）、`.gitignore`、对应 test |
| T4 | `client/src/views/AuthView.vue`、`router.ts`、`api/client.ts`、`api/types.ts`、`stores/auth.ts`、`views/KnowledgeView.vue`、`views/DocumentsView.vue`、`tests/*.test.ts` |

## 3. 状态与错误

- 新增 `DocumentStatus` / `KnowledgeBaseStatus` 枚举，`value()` 返回落库字符串；SQL 参数用枚举值，避免 KB-AI-014 硬编码字符串扫描告警。
- 业务错误消息进 `BusinessConstants`（如 `ERR_KB_NOT_FOUND`、`ERR_USERNAME_EXISTS`、`ERR_FILE_INVALID`），不在 controller 里写裸字符串。
- 跨租户统一 404，不区分“不存在”与“无权限”，避免枚举攻击。
- 单文档解析/切片/向量化失败：事务内更新 `document.status=FAILED, error=<message>`，响应仍 201；基础设施不可用（写文件失败）才 502。

## 4. 测试策略与覆盖率

- 每卡先写失败测试（红灯证据），再实现；禁止删/跳测试凑绿。
- T1：`RegisterUseCaseTest`（成功/重名/弱口令）、`JdbcUserStoreTest`（H2 存/查）、`AuthControllerRegisterTest`（MockMvc 200/400/409）。
- T2：`JdbcKnowledgeBaseStoreTest`（H2 按租户隔离）、`KnowledgeBaseControllerTest`（两个 JWT 交叉访问 → 404）。
- T3：`UploadDocumentUseCaseTest`（mock parser/embed/store，验证调用顺序与 chunk 数）、`LocalFileStoreTest`（路径穿越/同名文件）、`DocumentControllerTest`（multipart 201 COMPLETED/FAILED、跨租户 404）、`TikaTextParserByteTest`（文本/MD 字节解析）。
- T4：`node:test` 覆盖 token 读写、`authHeader`、请求体构造；`vue-tsc` + `vite build` 验收 UI。
- H2 不支持 `vector` 列与 hnsw 索引：切片落库断言用 Mockito 捕获 SQL/参数，真实 pgvector 联调列为未覆盖（G1 已知）。
- G4 目标：后端每模块行覆盖率 ≥90%、前端纯逻辑测试全绿；实际数字写入 evidence，未达标先补测试或评审排除项，不静默放行。
- 全量测试若触发敏感审批超时，按既有经验分 4 批明确类名执行，不重复原命令。

## 5. 契约对齐

以 `contract.md` §1–§7 为唯一事实源：逐字段核对 DTO 名称/类型/可空、HTTP 状态、错误 `error` 文案、租户来源规则；前端 `api/types.ts` 镜像后端 DTO，`vue-tsc` 负责编译期对齐。

## 6. 风险与回滚

| 风险 | 处理 |
|---|---|
| 上传文件名路径穿越 | 服务端生成 docId，文件名清洗（去分隔符/`..`），objectKey 只由服务端拼装 |
| 大文件占内存 | 限制 100MB；超限 400；不流式落盘为已知简化 |
| 并发注册同名 | `kb_user.username` 已有 UNIQUE；捕获约束异常转 409 |
| Embedding 无 key | 默认 mock provider，1024 维，离线可跑；真实 DashScope 列为未覆盖 |
| 无 Docker/PG | 后端用 H2 + Mockito；真实 pgvector 端到端待环境就绪后补验 |
| 回滚 | 所有表结构变更是 additive；上传目录 gitignore、不删用户文件；回滚 `git revert -m 1 <merge>`，保留 `feat/KB-AI-015` |

## 7. 验证命令

```bash
# 后端（仓库根）
MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" \
  mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test
MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" \
  mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package

# 前端
cd client && npm ci && npm test && npx vue-tsc --noEmit && npx vite build

# 静态门禁
python "C:/Users/Administrator/.workbuddy/skills/develop-loop-skill/scripts/dev_loop_lint.py" \
  --root "E:/workspace/ai-knowledge-base" --staged
python "C:/Users/Administrator/.workbuddy/skills/develop-loop-skill/scripts/dev_loop_lint.py" \
  --root "E:/workspace/ai-knowledge-base" --dupes
```
