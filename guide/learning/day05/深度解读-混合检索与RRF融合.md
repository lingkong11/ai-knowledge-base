# 深度解读 · 混合检索（BM25 + 向量 + RRF）与评估基线

> 基于真实源码，来源：
> - `E:/repo/org/springframework/ai/spring-ai-rag/2.1.0/spring-ai-rag-2.1.0-sources.jar`
> - `E:/repo/org/springframework/ai/spring-ai-vector-store/2.1.0/spring-ai-vector-store-2.1.0-sources.jar`
> 版本：Spring AI 2.1.0 / 核验日期：2026-12-16
> 说明：BM25 与 RRF 在 Spring AI 2.1 **无内置实现**（jar 类清单已核验），是我们自己写的纯 Java 类；本文用框架自带的融合器与向量检索源码作为"为什么需要自己做"的对照证据。

---

## 一、是什么（建立直觉）

一次检索不是只有一种"找法"：

- **BM25（稀疏/词法召回）**：把 query 和文档都切成词，按"这个词在这篇文档出现多少次、在多少篇文档出现过"打分。像在书里查关键词——**词面对得上就准，换种说法就抓瞎**。
- **向量（稠密/语义召回）**：把文本压成一个数字向量，靠向量夹角（余弦）判断相似。像按"意思"找——**换个说法也能找到，但精确的专有名词/数字反而可能不准**。
- **RRF 融合**：把两路的**排名**合成一份。它不管两路分数能不能比，只看"这篇文档在你那路排第几"。

为什么 Spring AI 不直接给个混合检索？看它的 jar 类清单：`spring-ai-rag-2.1.0.jar` 里只有 `VectorStoreDocumentRetriever`（单路向量检索）和 `ConcatenationDocumentJoiner`（拼接去重），**没有 BM25、没有 RRF**。所以这两块要自己实现——这恰好是面试能体现"懂原理"的地方。

---

## 二、BM25：公式拆解与参数机理

### 2.1 从 TF-IDF 到 BM25

最朴素的想法是 TF-IDF：某词在文档里出现越多（TF 高）、越少文档含它（IDF 高），文档越相关。BM25 在两点上更聪明：

```
score(Q,D) = Σ_{t∈Q}  IDF(t) · [ tf(t,D) · (k1+1) ] / [ tf(t,D) + k1 · (1 - b + b·|D|/avgdl) ]
             └─稀有词更重要─┘  └────────词频项（饱和）────────┘ └────长度归一化────┘
```

**IDF 项**（Robertson/Sparck Jones，平滑版）：

```
IDF(t) = ln( 1 + (N - df(t) + 0.5) / (df(t) + 0.5) )
```

- N = 文档总数，df(t) = 含词 t 的文档数。
- 实测抽样（10 篇语料）：`住宿` 的 IDF=1.482，`的` 这类高频字 IDF 更高（在小语料里恰好因为 df 低）——注意小语料的 IDF 不稳，真实系统要足够大的语料。

### 2.2 参数机理：k1 与 b（四件套之"参数机理"）

| 参数 | 默认值 | 作用 What | 原理 How | 场景 | 建议值 |
|---|---|---|---|---|---|
| **k1** | 1.5 | 词频饱和点 | 分母里的 `tf + k1·(...)`：tf 远大于 k1 时，词频项趋近 `k1+1` 不再增长——防止"重复 100 次"刷分 | 短文档/标题检索 | 1.2~1.5 |
| | | | | 长文档、词频分布重 | 1.5~2.0 |
| **b** | 0.75 | 长度归一化强度 | `1 - b + b·|D|/avgdl`：b=1 完全按长度惩罚长文档，b=0 完全不惩罚 | 文档长度差异大 | 0.75 |
| | | | | 文档长度均匀 | 0（关掉归一化）|

**直觉**：k1 回答"一个词重复多少算够"，b 回答"长文档该不该吃亏"。这两个值不是拍脑袋——它们是 TREC 检索评测调出来的经验值，工程里几乎不动，但面试要能讲清它们在公式里干了什么。

### 2.3 源码链路（我们的实现）

```
Bm25Retriever 构造
  ├ tokenize 每篇文档          Bm25Retriever.java:45
  ├ 统计 df（含词文档数）       :48  df.merge(t,1,Integer::sum)
  └ 算 avgdl（平均 token 数）   :50
search(query)
  ├ tokenize query + 统计 qtf  :69-70
  ├ 逐文档累加 IDF·词频项        :71-76
  │   ├ idf(t)                :54-57
  │   └ denom = tf + k1·(1-b+b·dl/avgdl)   :74
  │   └ score += idf(t)·tf·(k1+1)/denom    :75
  └ 按分数降序取 topK           :77-78
```

---

## 三、向量侧：余弦相似度（框架源码）

 Day5 的稠密召用 `SimpleVectorStore`，源码 `SimpleVectorStore.java:150-160`：

```java
public List<Document> doSimilaritySearch(SearchRequest request) {
    float[] userQueryEmbedding = getUserQueryEmbedding(request.getQuery());          // :151 embed query
    return this.store.values().stream()
        .filter(document -> doFilterPredicate(request.getFilterExpression()).test(document))  // :154 过滤先行
        .map(content -> content.toDocument(
            EmbeddingMath.cosineSimilarity(userQueryEmbedding, content.getEmbedding())))      // :156 余弦
        .filter(document -> document.getScore() != null
                && document.getScore() >= request.getSimilarityThreshold())          // :157 阈值
        .sorted(Comparator.comparing(Document::getScore).reversed())                  // :158 排序
        .limit(request.getTopK())                                                     // :159 topK
        .toList();
}
```

设计要点（每层框架替你做了什么）：
- `:151` query 也走同一个 embedding 模型——**query/document 必须同模型同空间**，否则余弦无意义（呼应 Day4 的 query textType）。
- `:154` 过滤在 `:156` 算相似度**之前**——这是 Day4 权限预过滤的源码铁证，Day5 叠加过滤时直接复用。
- `:270` `cosineSimilarity`：向量点积 / 模长乘积，值域 [-1,1]（mock embedding 已 L2 归一，退化为点积）。

**关键提醒**：余弦分数的量纲是 0~1，BM25 分数能到个位数甚至两位数（实测 d01=9.97）。下一节解释为什么这决定了融合必须用排名。

---

## 四、RRF：为什么用排名不用分数（核心）

### 4.1 量纲问题：分数的陷阱

`ConcatenationDocumentJoiner.java:54-63`（Spring AI 自带融合器）的真实做法：

```java
return new ArrayList<>(documentsForQuery.values().stream()
    .flatMap(List::stream)
    .flatMap(List::stream)
    .collect(Collectors.toMap(Document::getId, Function.identity(),
            (existing, duplicate) -> existing))            // :58 按 id 去重，保留首次
    .values().stream()
    .sorted(Comparator.comparingDouble(
        (Document doc) -> doc.getScore() != null ? doc.getScore() : 0.0).reversed()) // :61 直接按分数排
    .toList());
```

它的融合 = 拼接 + 去重 + **按 score 排序**。问题来了：BM25 给 d01 打 9.97，余弦给 d10 打 0.44，直接排序永远 BM25 赢——**但这不代表 BM25 的结果在语义检索里也更相关**。分数跨方法不可比，是混合检索的第一个坑。

### 4.2 RRF 公式与 k 的机理

```
RRF(d) = Σ_{sources i}  1 / (k + rank_i(d))
```

- **rank_i(d)**：文档 d 在第 i 路里的名次（第 1 名 rank=1）。
- **只用排名**：第 1 名贡献 `1/(60+1)=0.0164`，第 2 名 `1/62=0.0161`——两路都靠前的文档，贡献相加，自然胜出。
- **k 的作用**（参数机理）：
  - k 小（如 1）：`1/(1+1)=0.5` vs `1/(1+2)=0.33`，头名 vs 次名差距大 → **更信第一名**。
  - k 大（如 100）：`1/101=0.0099` vs `1/102=0.0098`，差距极小 → **更民主**，弱化头名。
  - k=60 是 Cormack 等人 2009 年 RRF 论文的经验值。

**场景表**：

| 场景 | k 建议 | 原因 |
|---|---|---|
| 默认混合检索 | 60 | 论文经验值，稳健 |
| 相信某一路特别准 | 小（1~10） | 放大头名优势 |
| 多路质量接近、想民主融合 | 大（100+） | 抹平头名差异 |
| 小语料/排名稀疏 | 影响很小（今天实测 k=1~100 结果一致） | 分母 k 的变化被稀疏排名淹没 |

### 4.3 源码链路（我们的实现）

```
RrfFusion.fuse(topK, lists...)          RrfFusion.java:39-52
  ├ 遍历每一路 list                       :42
  │   └ rank = i+1                        :47
  │   └ score.merge(id, 1.0/(k+rank))     :48   核心公式
  ├ docMap 保存 Document（去重取首次）      :49
  └ 按 RRF 分数降序取 topK                :50-52
```

---

## 五、评估：Hit Rate 与 MRR（四件套之"使用场景"）

| 指标 | 定义 | 关注点 | 使用场景 |
|---|---|---|---|
| **Hit Rate@K** | topK 含正确答案的样本占比 | 找不找得到（召回） | RAG 首屏给 K 个切片，先保证答案在里面 |
| **MRR@10** | 正确答案 `1/rank` 的均值 | 排得靠不靠前（排序质量） | 用户只看第一条时，MRR 比 Hit Rate 更敏感 |
| Precision@K | topK 中相关文档比例 | 精确率 | 需要标注所有相关文档，成本高，今天不做 |

**为什么两个都要**：Hit Rate 是"有没有"，MRR 是"排第几"。今天主集里三方法 Hit@5 都到 1.0（都找得到），但 MRR 差距明显（BM25 1.0 vs 向量 0.710）——**只看 Hit@5 会误以为三者一样好，MRR 揭穿了排序质量的差距**。这就是"记录失败样本、建基线"的意义。

**失败样本记录**（挑战集里 BM25@3 漏掉的）：
- "去外地办事车票钱能不能报？" → 应命中 d01，BM25 漏（文档写的是"交通费实报实销"，词面无"车票"）
- "工作干满多久才有休假？" → 应命中 d05，BM25 漏（文档写"入职满一年享5天年假"，词面无"干满""休假"）

---

## 六、对应到工程能力的取值点

1. **算法可插拔**：BM25 / 向量 / RRF 各自成类，通过接口 `Retriever` 注入评估器——换任一算法不动其他代码。这是"面向接口编程"的落地。
2. **模型层与算法层解耦**：今天用 mock embedding，换 `DashScopeEmbeddingModel`+`PgVectorStore` 时，BM25/RRF/评估器一行不改（进阶任务）。
3. **评估驱动调参**：k 值、topK、k1/b 都不是拍脑袋——用 Golden Set 跑出来看。今天诚实发现"小语料 k 不敏感"，就是数据驱动的结论。
4. **Bean 隔离**：hybrid 包的 embedding 在方法内 new，不注册 Bean，避免与上午 `RagConfig` 的同类型 Bean 冲突——多套 demo 共存的工程技巧。

---

## 七、面试 30 秒话术

> "Day5 我做了 BM25 + 向量 + RRF 的混合检索，并建了 20 条 Golden Set 评估基线。关键点有三个：第一，BM25 和向量互补——BM25 抓词面、向量抓语义，我用一组口语改写的挑战集证明 BM25 遇到词面失配 Hit@1 会从 1.0 掉到 0.375。第二，融合必须用排名不能用分数，因为 BM25 分数和余弦分数不可比；Spring AI 自带的 ConcatenationDocumentJoiner 是直接按 score 排序的，所以我自己实现了 RRF，用 1/(k+rank) 累加排名贡献。第三，评估驱动——Hit Rate 看召回、MRR 看排序，主集里三方法 Hit@5 都是 1.0 但 MRR 差很多，说明只看召回会误判。我还诚实发现 RRF 提升的是召回鲁棒性不是精度：一路强一路弱时反而拉低 Hit@1。整个链路用 mock embedding 就能验证，换真实模型算法层不动。"

---

## 八、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| Spring AI 无 BM25/RRF（只有拼接 joiner） | `spring-ai-rag-2.1.0.jar` 类清单：`retrieval/join/ConcatenationDocumentJoiner`、`retrieval/search/VectorStoreDocumentRetriever` |
| 框架 joiner 直接按 score 排序、无 RRF | ConcatenationDocumentJoiner.java:54-63 |
| 框架 joiner 去重保留首次 | ConcatenationDocumentJoiner.java:58 |
| 向量检索 embed query | SimpleVectorStore.java:151 |
| 过滤在相似度计算之前 | SimpleVectorStore.java:154（cosine 在 :156） |
| 余弦相似度计算 | SimpleVectorStore.java:156；定义 :270 |
| topK 截断 | SimpleVectorStore.java:159 |
| BM25 公式（我们的实现） | Bm25Retriever.java:71-76 |
| IDF 平滑公式 | Bm25Retriever.java:54-57 |
| RRF 核心公式 1/(k+rank) | RrfFusion.java:48 |
| k 默认值 60 | RrfFusion.java:22（DEFAULT_K） |
| Hit Rate / MRR 实现 | GoldenSetEvaluator.java:76-97 |
| 20 条 Golden Set | GoldenSetEvaluator.java:36-59 |
| 8 条挑战集 | GoldenSetEvaluator.java:62-73 |
