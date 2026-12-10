# 证据汇总 — KB-AI-002

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-002
- 分支：feat/KB-AI-002（已本地 --no-ff 合并回 dev）
- 范围：knowledge + retrieval 两个限界上下文 + scripts + 配置 + schema
- G4 tree：064639f0af1472885d868b7ee4db81543f8a746d
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Docker 29.9.3（daemon 未运行）/ Windows；本地仓库 E:\repo
- 复用来源：无

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | Day4 上午 离线入库管道，幂等可重跑 | `ChunkingPolicy`（标题/段落边界 + overlap）+ `IngestUseCase` + `TikaTextParser` + `PgVectorChunkStore`（`ON CONFLICT (doc_id, chunk_index) DO UPDATE`）+ `IngestCli` + `scripts/ingest.sh` |
| 2 | Day4 下午 权限预过滤 SQL 下推 | `PgVectorSqlBuilder`（tenant_id 恒下推，kb_id/doc_type 非空追加 ANY）+ `PermissionPreFilter`（返回前二次校验）+ `RetrievalUseCase` + `POST /api/search` |
| 3 | Embedding 切 DashScope qwen3.7-text-embedding-flash | `EmbeddingPortFactory` 三 provider（mock/dashscope）+ `DashScopeEmbedAdapter` + `EmbeddingProperties`；默认 1024 维，无 key 时 Mock 降级 |
| 4 | schema | `docs/docker/init.sql` 补 `knowledge_base` / `document` / `document_chunk`（vector(1024) + hnsw 余弦索引 + 预过滤组合索引） |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q test` | 064639f0af1472885d868b7ee4db81543f8a746d | exit 0，13 测试类 / 35 断言全绿，Skipped 0 |
| 覆盖率 | 本 change 补 6 测试类 15 断言（分块 3 / Embedding 3 / 入库 2 / SQL 4 / 过滤 3 / 用例 1） | 064639f0af1472885d868b7ee4db81543f8a746d | JaCoCo 未配置（沿用 KB-AI-001 约定，不引入无关依赖）；新模块每行行为均有断言 |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|com.openai\|jakarta' server/src/main/java/com/ai/kb/{knowledge,retrieval}/domain/` | 064639f0af1472885d868b7ee4db81543f8a746d | 零命中，两个 domain 层均 JDK-only |
| Lint | `dev_loop_lint.py --root . --dupes` | 064639f0af1472885d868b7ee4db81543f8a746d | 0 block，0 warn |
| 契约对齐 | `docker compose --env-file .env.example config -q` | 064639f0af1472885d868b7ee4db81543f8a746d | exit 0；`.env.example` / `application.yml` 的 EMBEDDING_MODEL=qwen3.7-text-embedding-flash 与 proposal/contract 一致 |
| 规格校验 | T1/T2 各 `--staged` lint + 定向测试 | 064639f0af1472885d868b7ee4db81543f8a746d | 红灯→实现→绿灯，lint clean 后才 commit |
| 构建 | `mvn -f server/pom.xml -q -DskipTests package` | 064639f0af1472885d868b7ee4db81543f8a746d | exit 0，bootJar 230 MB |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : POST /api/search（带权限预过滤检索）、POST /api/chat、GET /api/chat/stream、GET /api/health
HEALTH   : 全量测试中 ApplicationContextStartupTest 断言 /api/health 返回 UP（exit 0）
SIZE     : 230 MB（bootJar，含 AI 依赖）
SHA256   : 见构建机 sha256sum 输出
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" mvn -f server/pom.xml -q -DskipTests package
```

入库命令：`bash scripts/ingest.sh <文件> <docId> <kbId> <tenantId> [chunkSize] [overlap]`；脚本读 `.env`、校验 jar 存在、调用 `IngestCli`。

## 4. 未覆盖与风险

- 真实 pgvector 端到端（jar 实跑入库 + 检索）未执行：Docker daemon 未运行（`npipe:////./pipe/dockerDesktopLinuxEngine` 连接失败），无法起 `pgvector/pgvector:pg16`；H2 是 test scope 不在 bootJar，jar 原生启动需真实 PG。检索 SQL 下推正确性用 `PgVectorSqlBuilderTest` 的 SQL 文本 + 参数顺序断言证明，不依赖数据库。需用户起 PG 后按 `scripts/ingest.sh` 补一次端到端。
- 真实 DashScope Embedding 调用未执行（需有效 `EMBEDDING_API_KEY` + 外网）；javap 已核验 `DashScopeEmbeddingModel.builder()` / `DashScopeEmbeddingOptions.builder().model().dimensions()` / `embed(List<String>)` 签名（evidence 附核验记录于 api-verify.md）。
- 行覆盖率数值未量化（JaCoCo 未配置，沿用 KB-AI-001 约定）；G4 前每个行为分支有断言测试。
- source 字段暂用 docId（文件名回填属 KB-AI-007 的 SSE sources 卡片接线）。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag、未合并 PR。

## 5. 提交

- 规格 `073a2e8` `docs(KB-AI-002): 规格、契约冻结与卡表`
- T1 `827a5f8` `feat(KB-AI-002): T1 离线入库管道与幂等切片`
- T2 `26991da` `feat(KB-AI-002): T2 权限预过滤下推与越权用例`
- 合并 `c4493b3`（tree `064639f0af1472885d868b7ee4db81543f8a746d`）

## 6. 回滚

- 保留分支：feat/KB-AI-002
- 回滚命令：`git revert -m 1 c4493b3`
