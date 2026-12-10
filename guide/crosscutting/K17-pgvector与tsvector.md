# K17 pgvector 与 tsvector 两路检索的数据基础（横切，已落地 KB-AI-002/003）

## 学什么

同一张 `document_chunk` 表同时支撑两种检索：

- **pgvector 路**：`embedding vector(1024)` 列 + HNSW 索引（`vector_cosine_ops`）；查询用 `<=>` 余弦距离，`1 - (embedding <=> ?::vector)` 得相似度。
- **tsvector 路**：`search_vector tsvector` **生成列**（由 content 自动生成）+ GIN 索引；查询用 `search_vector @@ websearch_to_tsquery('simple', ?)`，`ts_rank(...)` 打分。

以及权限字段冗余：`tenant_id` / `kb_id` / `doc_type` 直接放 `document_chunk`，避免每次 join `document` 表。写入时由 `PgVectorChunkStore` 从 document 子查询带入。

## 怎么讲

> "一张切片表同时建两种索引：向量列上建 HNSW 做语义检索，tsvector 生成列上建 GIN 做关键词检索。两路各自下推权限条件后召回，再用 RRF 按名次融合。权限字段冗余在切片表上，避免检索时 join document 表。"

## 代码落点

- `docs/docker/init.sql` — `document` / `document_chunk` 表、`vector(1024)` 列、`search_vector` 生成列、HNSW + GIN 索引、`idx_chunk_prefilter` 组合索引。
- `retrieval/infrastructure/PgVectorSqlBuilder.java` — 向量路 SQL（K05）。
- `retrieval/infrastructure/Bm25SqlBuilder.java` — BM25 路 SQL（K06）。
- `knowledge/infrastructure/PgVectorChunkStore.java` — `ON CONFLICT` 幂等写入 + 向量 `?::vector` 转换。

## 证据

- `grep -n 'search_vector\|tsvector\|hnsw\|GIN' docs/docker/init.sql` 可见两种索引定义。
- SQL 构建器测试断言两种查询形态与参数顺序。

## 面试要点

- **追问：为什么用生成列而不是应用层算 tsvector？** 答：生成列由 PG 自动维护，content 更新时向量/全文索引一致，不需要应用层记得更新。
- **追问：中文分词怎么处理？** 答：`simple` 配置对无空格中文召回有限（已知限制，evidence 如实记录）；生产可换 `zhparser` 等中文分词扩展。
- **追问：HNSW 和 GIN 各适合什么？** 答：HNSW 适合近似最近邻（语义相似），GIN 适合倒排全文匹配（关键词精确）。
- **追问：维度为什么固定 1024？** 答：跟 DashScope `qwen3.7-text-embedding-flash` 默认维度对齐；改维度要重建列和索引，不静默改。

## 取舍

两路索引增加存储和写入成本，换来语义+关键词互补的召回质量。中文分词的限制如实标注，不用"已完美支持中文"糊弄。
