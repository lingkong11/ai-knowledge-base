# KB-AI-002 契约冻结

冻结时间：2026-12-10（用户「开干」确认）。跨模块按此实现，变更需重走 G1。

## 1. 入参 FilterSpec

```
FilterSpec(tenantId: String, kbIds: List<String>, docTypes: List<String>, topK: int)
```

- tenantId 必填非空；kbIds / docTypes 可空列表，空表示不限制该维度。
- topK 必须 > 0。

## 2. 检索 SQL 下推

固定形态（参数顺序即 WHERE 顺序）：

```sql
SELECT id, doc_id, content, 1 - (embedding <=> ?::vector) AS score
FROM document_chunk
WHERE tenant_id = ?
  AND kb_id = ANY(?::text[])
  AND doc_type = ANY(?::text[])
ORDER BY embedding <=> ?::vector
LIMIT ?
```

- 参数顺序：`[queryVectorStr, tenantId, kbIds, docTypes, queryVectorStr, topK]`。
- 过滤必须在 SQL 内完成；禁止先查全库再在 Java 侧过滤。
- kbIds / docTypes 为空时，对应 `ANY(?)` 条件以「匹配全部」的哨兵数组替代，保持参数个数固定，避免动态拼 SQL 破坏断言。

## 3. 出参 RetrievedChunk

```
RetrievedChunk(chunkId: String, docId: String, content: String, score: double, source: String)
```

- score 为余弦相似度（越大越近），取值 [-1, 1]。
- source 为文件名，用于 SSE sources 卡片（本 change 只产出，不接线）。

## 4. 分块策略

```
ChunkingPolicy.chunk(text: String, title: String, chunkSize: int, overlap: int): List<DocumentChunkDraft>
DocumentChunkDraft(index: int, content: String, title: String)
```

- chunkSize / overlap 来自知识库配置；overlap < chunkSize。
- 标题单独成片首行的前缀，不得丢失；正文按段落边界优先切分。
- chunk_index 从 0 递增，连续无跳号。

## 5. Embedding 端口

```
EmbedPort.embed(List<String> texts): List<float[]>
EmbedPort.dim(): int
```

- 返回向量长度必须等于 `dim()`；不等视为 provider 配置错误，抛异常。
- provider=dashscope 时 model=`qwen3.7-text-embedding-flash`，dim=1024；provider=mock 时返回确定性 1024 维向量。

## 6. 入库幂等键

- `document_chunk(doc_id, chunk_index)` 唯一键；`ON CONFLICT (doc_id, chunk_index) DO UPDATE SET content=..., embedding=...`。
- 重跑只更新，不新增行。

## 7. 与 KB-AI-003 的边界

- 本 change 只产出带权限预过滤的向量检索 SQL 与 `RetrievedChunk` 列表。
- BM25 / RRF 融合在 KB-AI-003 消费本契约的 `RetrievedChunk`，不改本契约字段。
