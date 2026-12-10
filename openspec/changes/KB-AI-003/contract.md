# KB-AI-003 契约冻结

冻结时间：2026-12-10（用户「开工，先做 KB-AI-003」）。跨模块按此实现，变更需重走 G1。

## 1. BM25 检索 SQL

```
Bm25SqlBuilder.build(FilterSpec spec, String queryText): SqlAndParams
```

- SQL 形态：`SELECT id, doc_id, tenant_id, kb_id, doc_type, content, ts_rank(search_vector, websearch_to_tsquery('simple', ?)) AS score FROM document_chunk WHERE search_vector @@ websearch_to_tsquery('simple', ?) AND tenant_id = ? [AND kb_id = ANY(?::text[])] [AND doc_type = ANY(?::text[])] ORDER BY score DESC LIMIT ?`
- 参数顺序：`[queryText, queryText, tenantId, (kbIds), (docTypes), topK]`。
- 权限过滤维度与 KB-AI-002 contract.md §2 一致（tenantId 恒下推，kb/doc 非空追加）。
- `search_vector` 为 `tsvector` 生成列，由 KB-AI-003 迁移脚本补到 `document_chunk`。

## 2. RRF 融合

```
RrfFusion.fuse(List<List<RetrievedChunk>> rankedLists, int k): List<RetrievedChunk>
```

- 公式：`score(d) = Σ 1 / (k + rank_i(d))`，rank 从 1 起算。
- 按 chunkId 去重：同一 chunkId 在多路出现时分数累加。
- 输出按融合分降序，score 为融合分（非余弦相似度）；source 取首次出现的 chunk 的 source。
- k 默认 60，必须 > 0；rankedLists 为空返回空列表。

## 3. 混合检索用例

```
HybridRetrievalUseCase.search(FilterSpec spec, String question): List<RetrievedChunk>
```

- 两路召回函数均为 `(FilterSpec, String) -> List<CandidateChunk>`：BM25 路第二参为 question（queryText），向量路第二参为 queryVector 字面量（由 EmbedPort 对 question 生成）。
- 两路都以同一个 FilterSpec 下推 SQL 权限过滤，再各自应用 `PermissionPreFilter` 二次校验，最后送入 RRF。
- 输出为 RRF 融合后的 `RetrievedChunk` 列表，长度 ≤ spec.topK。
- domain 不依赖 Spring/SDK；编排在 application，端口在 domain。

## 4. Golden Set 与评估

```
GoldenCase(question: String, relevantDocIds: List<String>)
EvalReport(datasetVersion, sampleCount, hitRate: double, failures: List<FailureCase>, note)
FailureCase(question, category: FailureCategory, detail)
FailureCategory: NO_RECALL | FILTERED | RANKED_OUT
```

- Golden Set：20 条，落 `server/src/main/resources/golden-set.json`（EvalController 运行时可读）；结构 `{version, cases:[{question, relevantDocIds, candidates}]}`，`candidates` 为该问题预期召回序列（含干扰项），供离线可复跑评估。
- 命中定义：topK 结果中至少一个 `docId` 属于 `relevantDocIds`。
- 离线探针 `OfflineEvalProbe`：从 case.candidates 取前 topK 作 topDocIds，全部 candidates 作 allDocIds，filteredOutDocIds 为空；无真实 pgvector 时用它产出基线报告。
- Hit Rate = 命中案例数 / 样本数；报告 `hitRate` 保留 4 位小数。
- 失败分类优先级：`NO_RECALL`（无候选）→ `FILTERED`（有候选但全被权限过滤）→ `RANKED_OUT`（有候选但 topK 外）。

## 5. 与相邻 change 的边界

- 消费 KB-AI-002 的 `FilterSpec` / `RetrievedChunk` / `PermissionPreFilter`，不改其字段语义。
- Rerank（D4）本 change 不做；KB-AI-007 演示脚本直接消费本 change 的 `EvalReport`。
- 不改 SSE `/api/chat/stream` 契约，不改 Prompt。
