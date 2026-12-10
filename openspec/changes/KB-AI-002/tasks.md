# KB-AI-002 Tasks

## T1 — 离线入库管道（Day4 上午）

- Change: KB-AI-002
- Spec: proposal.md SHALL-1/2/3/6；contract.md §4/§5/§6
- 目标: 解析→分块→Embedding→pgvector 幂等入库，无 key 时 Mock 可跑通。
- 范围: `knowledge/{domain,application,infrastructure}`、`modelgateway/infrastructure/EmbeddingPortFactory`、`init.sql`、`application.yml`、`.env.example`、`scripts/ingest.sh`。
- 不做: 不改 SSE / Prompt / 会话；不做 BM25 / RRF。
- 测试先行: `ChunkingPolicyTest`（边界+overlap+连续）、`EmbeddingPortFactoryTest`（维度1024/mock）、`IngestUseCaseTest`（重跑幂等 + 单文档失败不阻塞）。
- 实现: `DocumentChunkDraft`、`ChunkingPolicy`、`EmbedPort`、`IngestUseCase`、`DocumentChunkStore`（内存实现供测试/PG 实现供运行）、`EmbeddingPortFactory`、Tika 解析、`init.sql` 两张表。
- 验证命令:
  - `mvn -f server/pom.xml -q test -Dtest='ChunkingPolicyTest,EmbeddingPortFactoryTest,IngestUseCaseTest'`（exit 0）
  - `python <skill>/scripts/dev_loop_lint.py --root . --staged`（零 block）
- DoD: 三测试类全绿；重跑分片数不变；失败文档标记 FAILED；mock 维度 1024；commit `feat(KB-AI-002): T1 ...`。
- 依赖: 无（契约已冻结）。

## T2 — 权限预过滤下推（Day4 下午）

- Change: KB-AI-002
- Spec: proposal.md SHALL-4/5；contract.md §1/§2/§3
- 目标: FilterSpec 三条件 SQL 下推，越权 0 命中。
- 范围: `retrieval/{domain,application,infrastructure,interfaces}`、`contract.md` 同步。
- 不做: 不做混合检索与 Rerank；不改前端。
- 测试先行: `PgVectorSqlBuilderTest`（WHERE 三条件 + 参数顺序）、`PermissionPreFilterTest`（越权剔除）、`RetrievalUseCaseTest`（端到端用例编排）。
- 实现: `FilterSpec`、`RetrievedChunk`、`PgVectorSqlBuilder`、`PermissionPreFilter`、`RetrievalUseCase`、`SearchController`。
- 验证命令:
  - `mvn -f server/pom.xml -q test -Dtest='PgVectorSqlBuilderTest,PermissionPreFilterTest,RetrievalUseCaseTest'`（exit 0）
  - `python <skill>/scripts/dev_loop_lint.py --root . --staged`（零 block）
- DoD: SQL 断言含三 WHERE + 参数顺序；越权片 0 命中；commit `feat(KB-AI-002): T2 ...`。
- 依赖: T1（复用 EmbedPort / document_chunk schema）。

## G4 — 收口

- 全量理由: change 级收口，需证明两模块合并后无回归。
- 全量: `mvn -f server/pom.xml -q test`、`mvn -f server/pom.xml -q -DskipTests package`、`docker compose config -q`、lint `--staged --dupes`、domain import 检查、契约对齐。
- 覆盖率: 新模块 domain/application 行覆盖 ≥90%，infrastructure 关键类 ≥90%。
- 合并: 本地 `--no-ff` 到 dev，不 push；evidence.md 按严格模板，merge tree 在合并后回填。
