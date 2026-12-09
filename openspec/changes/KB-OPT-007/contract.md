# KB-OPT-007 契约：向量存储迁移 pgvector

## 范围

把 `EmbeddingService` 的 JVM HashMap 向量库迁移到 PostgreSQL + pgvector；保留无 API key 时的 Mock 能力。

## 存储契约

表 `document_embedding`（init.sql 已建，列固定 `vector(1536)`）：

| 列 | 说明 |
|---|---|
| chunk_id | UUID 主键，对应 DocumentChunk.id |
| knowledge_base_id | UUID，检索分区键 |
| document_id | UUID，删除文档时按此列清理 |
| model | VARCHAR(64)，写入时的 embedding model |
| dimension | INTEGER，写入时的向量维度 |
| embedding | vector(1536)，L2 归一化后的余弦向量 |

## 维度策略

- 预设默认 1536（openai/deepseek）；百炼 text-embedding-v3 为 1024。
- 写入前校验 `vector.size() == embeddingDimension()`，不符则拒绝并记日志。
- 维度变更（如 1536→1024）需 DBA 执行 `ALTER COLUMN embedding TYPE vector(1024)` 并 `REINDEX`；
  服务层只做检测与告警，不自动改列，避免锁表。
- Mock 向量按当前配置维度生成，与真实 API 同构。

## 检索契约

```sql
SELECT chunk_id AS id, knowledge_base_id, document_id,
       1 - (embedding <=> CAST(:queryVector AS vector)) AS score
FROM document_embedding
WHERE knowledge_base_id = :kbId
ORDER BY embedding <=> CAST(:queryVector AS vector)
LIMIT :topK
```

- `<=>` 为余弦距离，`1 - distance` 为余弦相似度，与旧内存实现同口径（越大越相似）。
- 返回字段兼容旧结构：`id`、`content`（从 document_chunk 关联取）、`score`（double）。
- `documentId`、`fileName` 供 SSE `onSources` 使用。

## 降级与异常

- DB 异常或 pgvector 扩展缺失 → 记录 warn，检索返回空列表（问答仍能走无来源生成，不 500）。
- 无 API key → Mock 向量，检索仍走 pgvector（可离线验证链路）。
- `deleteEmbedding` / `clearKnowledgeBase` 必须落库删除，防止文档删除后向量残留。

## 兼容

- `RAGService` / `DocumentService` 调用签名不变。
- 无需迁移旧数据：旧向量只在 JVM 内存，重启即丢；首次重新上传文档即写入新表。
