# K06 BM25 + 向量 + RRF 融合（Day5 上午，KB-AI-003）

## 学什么

两路检索互补：

- **BM25（关键词）**：`tsvector` + `websearch_to_tsquery('simple', ?)` + `ts_rank`。擅长精确术语、编号、专有名词。中文用 `simple` 分词对无空格文本召回有限（已知限制）。
- **向量（语义）**：`1 - (embedding <=> ?::vector)` 余弦相似度。擅长同义、泛化、表述差异。

**RRF（Reciprocal Rank Fusion）**：按名次融合，不依赖两路分数尺度。公式：

```
score(d) = Σ  1 / (k + rank_i(d))       (k=60)
```

只关心"在各路排第几"，不关心 BM25 的 12.3 和余弦的 0.87 怎么归一——这是它比加权分数求和稳的原因。

## 怎么讲

> "混合检索是 BM25 和向量两路召回后按名次融合。我不用加权分数求和，因为两路分数尺度完全不同，权重很难调。RRF 只看名次，每路贡献 1/(k+排名)，k 取 60。同一个 chunk 在两路都出现就累加贡献，这天然实现了去重。"

## 代码落点

- `retrieval/infrastructure/Bm25SqlBuilder.java` — `ts_rank(search_vector, websearch_to_tsquery('simple', ?))`，权限条件下推。
- `retrieval/domain/RrfFusion.java` — `fuse(List<List<RetrievedChunk>>, k)`；`ScoredChunk` 累加贡献；输出用融合分替换原始分。
- `retrieval/application/HybridRetrievalUseCase.java` — 编排两路召回 + 权限过滤 + 融合；两路都接收同一个 `FilterSpec`（早期 BM25 路只收 question，无法下推，已修）。
- `retrieval/domain/VectorLiteral.java` — `float[]` → pgvector 字面量 `[...]`。
- `docs/docker/init.sql` — `search_vector tsvector` 生成列 + GIN 索引。

## 证据

- `RrfFusionTest` 用交叉排名数据证明按名次而非原始分融合；断言去重与融合分替换。
- `Bm25SqlBuilderTest` 断言 `websearch_to_tsquery` / `ts_rank` / 权限下推。
- `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='Bm25SqlBuilderTest,RrfFusionTest,HybridRetrievalUseCaseTest' test`

## 面试要点

- **追问：为什么不做分数归一化再加权？** 答：BM25 无上界、余弦有界，分布差异大，归一化对异常值敏感；RRF 对名次鲁棒，且实现简单可测。
- **追问：k 为什么取 60？** 答：经验值，原始论文推荐； k 越大高位名次的区分度越小，k=60 在常见 topK 下平滑。
- **追问：两路都下推权限吗？** 答：都下推，用同一个 FilterSpec；任一漏下推都会破坏越权防线。

## 取舍

RRF 丢掉了"分差距多大"的信息（第 1 名和第 2 名的贡献差很小），换取跨检索器的鲁棒性。k 固定不随语料调，避免过拟合。
