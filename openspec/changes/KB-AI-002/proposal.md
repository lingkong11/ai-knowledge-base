# KB-AI-002 Proposal — 离线入库管道与权限预过滤

- Change: KB-AI-002
- 类型: Build-Feature（L2）
- 分支: feat/KB-AI-002（基于 dev @ e199329）
- 覆盖: 开发计划 Day4
- 状态: G1 已确认（用户 2026-12-10「1默认 / 2 DashScope qwen3.7-text-embedding-flash / 3确认 / 开干」）

## 背景

KB-AI-000/001 已交付模型网关、SSE 与 Prompt 隔离，但知识库仍无数据入口，问答拿不到上下文。本 change 补齐数据侧两道关：把文档解析切片向量化入库，并保证检索时先按权限过滤再算距离。

## 范围

1. 离线入库脚本：Tika 解析 → 语义分块（标题/段落边界 + overlap）→ Embedding → pgvector，幂等可重跑。
2. 权限预过滤：`FilterSpec(tenantId, kbIds, docTypes)` 作为 SQL WHERE 下推；越权文档不得进入候选集。
3. schema：`document` / `document_chunk` 两张表及组合索引。
4. Embedding：DashScope `qwen3.7-text-embedding-flash`，默认 1024 维；无 key 时 1024 维 Mock 降级。

## 非目标

- 不做 BM25 / RRF 混合检索（KB-AI-003）。
- 不做 Rerank（可砍）。
- 不改 SSE / Prompt / 会话链路，不动前端。
- 不接生产、不 push、不打 tag。

## SHALL 行为与验收

- **SHALL-1** 给定带标题与段落的文档，当执行分块，则切片沿标题边界切分，相邻片有 overlap，片序连续。
  验收：`ChunkingPolicyTest` 断言片数与首片标题、overlap 重叠文本。
- **SHALL-2** 给定同一文档重复入库，则 `document_chunk` 不产生重复行。
  验收：`IngestUseCaseTest` 用内存仓储重跑两次，断言分片数不变且内容被更新。
- **SHALL-3** 给定批次中一份文档解析失败，则其余文档继续入库，失败文档标记 FAILED 并记原因。
  验收：`IngestUseCaseTest` 注入抛异常的解析器，断言批次继续与失败状态。
- **SHALL-4** 给定 FilterSpec 含 tenantId/kbIds/docTypes，当构建检索 SQL，则三条件出现在 WHERE 且参数按同序绑定。
  验收：`PgVectorSqlBuilderTest` 断言 SQL 含 `tenant_id = ?`、`kb_id = ANY(?)`、`doc_type = ANY(?)` 与参数顺序。
- **SHALL-5** 给定租户 A 的查询与租户 B 的候选片，当执行权限过滤，则 B 的片 0 命中。
  验收：`PermissionPreFilterTest` 断言越权片被剔除、同租户片保留。
- **SHALL-6** 给定 EMBEDDING_PROVIDER=mock，当构建 EmbeddingPort，则返回 1024 维向量且不请求外部服务。
  验收：`EmbeddingPortFactoryTest` 断言维度与 provider 名。

## 决策依据

- 阿里云百炼文档：`qwen3.7-text-embedding-flash` 支持 256/512/768/1024 维，默认 1024；与方案 §6 `vector(1024)` 一致，不改列。
- D3 权限预过滤：用户选默认（方案 §12 建议①）——tenant_id + doc_type 下推 SQL，本 change 增加 kb_id 维度。
- 无真实 pgvector 实例时，下推正确性用 SQL 文本断言 + 参数顺序断言证明，不依赖数据库。

## 风险与止损

- DashScope Java SDK 的 Embedding 方法签名未经 javap 核验：先 `javap` 核验 `DashScopeEmbeddingModel` / `EmbeddingModel.embed` 签名，再实现；同一失败 2 次即 blocked + 证据停。
- 无 key 集成测试不可跑：单测全部走 Mock；真实 provider 仅在 evidence 记「未执行，需用户注入 key」。
- 维度不一致：factory 校验返回向量长度 == 配置 dim，不等即抛异常，不静默写库。
