# KB-AI-015 G4 验证记录（草案，未合并）

> 当前尚未进入 G4.5：覆盖率未达 90%，且合并需用户单独确认。本文件记录 G4 实测结果，正式 `evidence.md` 在合并后按模板补齐 merge hash / tree。

## A. 环境指纹

- OS：Windows（win32），shell：Bash；JDK 17（`D:/Install/JDK17`），Node v22.23.4。
- 后端：Spring Boot 4.2.0 / Spring AI Alibaba 2.1.0.1；Maven local repo `E:/repo`；JaCoCo 0.8.13。
- 前端：Vue 3 + Vite 6.4.6 + vue-tsc 2.2.x；`npm test` 走 `node --experimental-strip-types --test tests/*.test.ts`。
- 无 Docker daemon / 无真实 PG / 无模型 key；用 H2（PostgreSQL 模式）+ MockMvc + MockEmbedAdapter 验证，真实 pgvector 与 MinIO 未端到端。
- G4 tree：`2c272b1aa9c0cb7c4f44153d1118daf22e49f2c5`（含 JaCoCo 配置提交 `16a7dce`）。

## B. 门禁执行结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 2c272b1a | exit 0；75 测试类 / 226 测试，failures 0 / errors 0 / skipped 0 |
| 覆盖率 | 同上（JaCoCo report） | 2c272b1a | 行覆盖率 1684/1928 = 87.3%（低于 90% 目标） |
| 静态分析 | `grep -R Spring/SDK imports knowledge/domain identity/domain` | 2c272b1a | 零命中，domain 保持 JDK-only |
| Lint | `dev_loop_lint.py --root E:/workspace/ai-knowledge-base --dupes` | 2c272b1a | exit 0，零 block |
| 前端测试 | `cd client && npm test` | 33b5a15 | exit 0；27 测试全绿 |
| 前端类型检查 | `npx vue-tsc --noEmit` | 33b5a15 | exit 0 |
| 前端构建 | `npx vite build` | 33b5a15 | exit 0；`dist/assets/index-*.js` 136.52 kB |
| 后端打包 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package` | 2c272b1a | exit 0 |
| 契约对齐 | Controller 端点 + Security 放行 + DTO 逐字段比对 | 2c272b1a | 新端点 6 个，字段一致；租户只取 principal |

- 每卡红灯→实现→绿灯：T1 编译失败（缺 `TenantStore`/`RegisterUseCase`/`save`/`encode`）→ 实现 → 定向 16 测试 exit 0；T2 编译失败（缺 KB 领域/端口）→ 实现 → 定向 7 测试 exit 0；T3 编译失败（缺上传端口/用例）→ 实现 → 定向 10 测试 exit 0；T4 3 个新测试全红 → 实现 → 前端 27 测试 exit 0。

## C. 契约对齐表

| 契约项 | 事实源 | 实现 | 对齐 |
|---|---|---|---|
| `POST /api/auth/register` | contract §1 | `AuthController.register` + `RegisterUseCase` | 200 同 LoginResponse；400/409；filter 也放行 ✓ |
| `POST /api/auth/login` | contract §1（兼容） | 原 `LoginUseCase` 未改签名 | 错误口令仍 401 ✓ |
| `POST/GET /api/knowledge-bases` | contract §1 | `KnowledgeBaseController` + DTO | 201/200，字段一致，chunkSize/overlap 缺省 800/80 ✓ |
| `GET /api/knowledge-bases/{id}` | contract §1 | `FindKnowledgeBaseUseCase` | 跨租户 404（双 token MockMvc 验证）✓ |
| `POST /api/knowledge-bases/{kbId}/documents` | contract §1/§4 | `DocumentController` + `UploadDocumentUseCase` | multipart `file`，201 + status/chunkCount，400/404/502 ✓ |
| `GET /api/knowledge-bases/{kbId}/documents` | contract §1 | `ListDocumentsUseCase` | 200 items，跨租户 404 ✓ |
| 前端 DTO | contract §6 | `api/types.ts` + `api/client.ts` | token `kb.token`、Bearer 头、FormData 字段 `file` ✓ |

## D. 交付内容

- T1 `f0ce8ca`：注册开租户 + BCrypt 哈希 + 自动签发 JWT；`PasswordVerifier`/`UserStore` 用 default 方法保持既有 lambda 兼容。
- T2 `6143c04`：KnowledgeBase 领域/端口/JDBC 存储、创建/列表/查询用例、Controller；租户过滤在 SQL 与用例两层。
- T3 `6612928`：Document 领域/端口/JDBC 存储、本地文件存储（路径清洗）、上传→`parse(byte[])`→分块→Embedding→pgvector 落库、状态与错误可见；`IngestUseCase` 增加按 KB 分块配置的重载；init.sql 给 document 增 `chunk_count`。
- T4 `33b5a15`：登录/注册页、路由守卫、token 存储与 Bearer 注入、知识库真实列表/新建、文档上传/列表。
- G4 `16a7dce`：接入 JaCoCo 覆盖率报告。

## E. 未覆盖与风险（如实记录）

- **覆盖率未达标**：整体行覆盖率 87.3%，低于 develop-loop 的 90% 目标。低于 90% 的包包括 `knowledge/infrastructure` 55.7%（含未测的离线 `IngestCli`、`PgVectorChunkStore`）、`identity/interfaces` 75.0%（登录 401 分支未覆盖）、`identity/domain` 75.0%、`retrieval/infrastructure` 73.2%、`modelgateway/infrastructure` 72.9% 等，多数为前序 change 存量。按流程本 change **不标记为 G4 完全通过**，需补测或评审排除项后再合并。
- 真实 pgvector 端到端（HNSW 索引、`<=>` 检索）未跑（无 PG daemon）；H2 无法承载 `vector` 列，DocumentChunkStore 在集成测试中被 mock。
- 真实 DashScope Embedding / Rerank 未调用（无 key）；默认 mock provider 1024 维。
- 文件解析字节测试只覆盖文本/MD；未放真实 PDF/DOCX 二进制样本，Tika 对复杂格式的解析未实测。
- MinIO 对象存储未接线（G1 Q2 选本地磁盘）；异步入库与进度轮询未做（G1 Q3 选同步）。
- 真实浏览器联调/截图未做；UI 验收靠 vue-tsc + vite build + 纯逻辑 node 测试。
- 不 push、不打 tag、不部署；`origin/dev` 未更新。

## F. 提交与合并状态

- 规格冻结 `874a247`；T1 `f0ce8ca`；T2 `6143c04`；T3 `6612928`；T4 `33b5a15`；JaCoCo `16a7dce`。
- **未合并**：当前仍在 `feat/KB-AI-015`，G4.5 合并需用户单独确认，且覆盖率缺口需先处理。
- 回滚预案：合并后 `git revert -m 1 <merge-commit>`；保留 `feat/KB-AI-015`；`document.chunk_count` 为 additive 变更；上传目录 `./uploads` 已 gitignore，不随回滚删除用户文件。
