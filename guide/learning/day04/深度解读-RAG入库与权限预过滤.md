# 深度解读 · RAG 入库管道与权限预过滤

> 本文是 Day4 的原理补充。要求：**基于真实源码**解读，不凭记忆编造。
> 源码来源（本地 `E:/repo` 的 `*-sources.jar`，解包逐行阅读）：
> - `org/springframework/ai/spring-ai-commons/2.1.0/spring-ai-commons-2.1.0-sources.jar` → `TokenTextSplitter.java`、`TextSplitter.java`、`Document.java`
> - `org/springframework/ai/spring-ai-model/2.1.0/spring-ai-model-2.1.0-sources.jar` → `EmbeddingModel.java`
> - `org/springframework/ai/spring-ai-vector-store/2.1.0/spring-ai-vector-store-2.1.0-sources.jar` → `SimpleVectorStore.java`、`SearchRequest.java`、`FilterExpressionBuilder.java`
> - `com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/...-sources.jar` → `DashScopeEmbeddingModel.java`
> 版本：Spring AI 2.1.0 / Spring AI Alibaba 2.1.0.1 / Boot 4.2.0 / Java 17
> 核验日期：2026-12-15

---

## 引子：为什么"权限预过滤"是 RAG 里最不能省的一步

先讲一个面试高频问题：**用户问"我的一线城市住宿费能报多少"，RAG 系统答对了，这算合格吗？**

不算。因为模型答对的代价，可能是检索时把**别的租户的差旅制度**、甚至**HR 的薪酬保密制度**一起塞进了 Context。答对是运气，泄露是必然。真正的合格标准是：**在向量检索发生之前，先把不属于当前用户的数据从候选集里剔掉**——这就是权限预过滤（pre-filter）。

今天这篇深度解读拆四件事：切块（TokenTextSplitter）、向量化（EmbeddingModel）、入库（VectorStore）、带过滤的检索（SearchRequest + Filter.Expression）。每一件都回答"设计原理 + 源码证据 + 参数机理 + 使用场景"。

---

## 一、语义分块：TokenTextSplitter 到底怎么切

### 1.1 是什么（建立直觉）

一句话：它把一篇长文档切成一串**大小受控、彼此重叠、尽量按句子边界断开**的小块（chunk）。

类声明（`TokenTextSplitter.java:39`）：

```java
public class TokenTextSplitter extends TextSplitter {
```

关键点：**单位是 token，不是字符，也不是字数**。这是新手最大的认知坑——中文里一个汉字在 cl100k 编码下常常占 1~2 个 token，所以 `chunkSize=20` 中文只能装十来个字。实测时我们把 `chunkSize` 从 20 调到 100，切片就从"每块几个字"变成"每块一整段制度"。

### 1.2 构造器校验：先立规矩

`TokenTextSplitter.java:129-136` 的私有构造器里有一串断言（四条与分块直接相关）：

```java
Assert.isTrue(chunkSize > 0, "chunkSize must be greater than zero");
Assert.isTrue(chunkOverlap >= 0, "chunk overlap must not be negative");
Assert.isTrue(chunkOverlap < chunkSize, "chunk overlap must be less than chunk size");
Assert.isTrue(maxNumChunks > 0, "maxNumChunks must be greater than zero");
```

**设计要点**：配置错误在构造期就炸（fail-fast），而不是等切到一半才发现。`chunkOverlap < chunkSize` 这条尤其重要——overlap 若 ≥ chunkSize，滑动窗口会倒退或原地打转，永远切不完。

### 1.3 核心算法：滑动窗口 + 标点优化（这就是"语义"二字的来源）

`doSplit(String text, int chunkSize, int chunkOverlap)` 在 `:183-242`，主干逻辑：

```
doSplit(text, chunkSize, chunkOverlap)          :183
  ├ tokens = getEncodedTokens(text)             :188   ① 先编码成 token 序列
  ├ if tokens.size() <= chunkSize → 单块返回     :191   ② 短文本不切
  └ while position < tokens.size():             :203   ③ 滑动窗口
       ├ chunkTokens = tokens[position, chunkEnd] :207   取窗口
       ├ optimizedText = optimizeChunkBoundary(...) :218  ★按标点回退断句
       ├ advance = max(1, tokenCount - chunkOverlap) :227 ★前进步长=窗口-overlap
       └ position = reachedEnd ? size : position + advance :236
```

两个必须讲透的点：

**（1）overlap 的数学本质（`:225-227`）**

```java
int advance = Math.max(1, finalChunkTokenCount - chunkOverlap);
position = reachedEnd ? tokens.size() : position + advance;
```

窗口宽度是 `chunkSize`，但每次只前进 `chunkSize - chunkOverlap`。所以相邻两块**共享 `chunkOverlap` 个 token**。为什么要重叠？因为切块最怕把一句话从中间劈开——重叠给跨块的句子留了缓冲，检索时任一块命中都能拿到完整语义。`Math.max(1, ...)` 保证窗口至少前进 1 个 token，死循环的门被焊死了。

**（2）"语义分块"是标点边界优化（`:216-219`）**

```java
String optimizedText = (chunkEnd < tokens.size()) ? optimizeChunkBoundary(chunkText) : chunkText;
```

注意条件 `chunkEnd < tokens.size()`：**最后一块永远不在标点处截断**（源码注释 `:216-217` 明说 "so the last chunk is never cut at punctuation"）。前面的块会尝试回退到最近的标点断句，让块边界落在句号/分号上，而不是硬生生切半个词。这就是它比"固定字数切割"更"语义"的原因——它不是真的做语义理解，而是**用标点作为语义边界的廉价近似**。

> 面试话术：TokenTextSplitter 用滑动窗口切块，窗口 `chunkSize`、步长 `chunkSize - chunkOverlap`，相邻块重叠以保留跨块语义；再用标点边界优化把切点回退到句末，是对语义边界的近似，最后一块不回退以免丢尾部。

### 1.4 参数机理与场景表

| 参数 | 作用 | 默认值（源码 Builder） | 我们传的值 | 机理 |
|---|---|---|---|---|
| `chunkSize` | 单块目标 token 数 | `DEFAULT_CHUNK_SIZE`（:308） | 实测 100 | 越大上下文越完整，但检索精度下降、token 成本上升 |
| `chunkOverlap` | 相邻块重叠 token 数 | `DEFAULT_CHUNK_OVERLAP`（:310） | 20 | 一般取 chunkSize 的 10~20%，太大会冗余 |
| `minChunkSizeChars` | 块最小字符数（低于则并入相邻） | `MIN_CHUNK_SIZE_CHARS`（:312） | 20 | 过滤碎块，中文建议 ≥20 |
| `maxNumChunks` | 最多切几块（防爆炸） | 默认较大（:313 区） | 默认 | 上限保护 |
| `keepSeparator` | 是否保留换行符 | 默认 false | 默认 | false 时换行替换为空格（`:240`） |

Builder 方法 `withChunkSize`/`withChunkOverlap` 源码在 `:330-338`，`build()` 在 `:365-367`。

**场景反推参数**：

| 场景 | chunkSize | overlap | 原因 |
|---|---|---|---|
| 制度问答（Structured 短条款） | 100~200 | 20~40 | 保留完整条款，中文 token 折算要放大 |
| 长文档/论文 | 300~500 | 50~100 | 上下文完整优先，配合 rerank |
| 高精确匹配（FAQ） | 50~100 | 10~20 | 块越小命中越准，配 topK 大一些 |

### 1.5 一个隐藏设计：切块自动继承元数据

这是 Day4 的关键便利。`TextSplitter.createDocuments()` 在 `:104-109` 把原 Document 的 metadata 复制给每个切片，并在 `:111-113` **额外注入三个切片元数据**：

```java
Map<String, Object> enhancedMetadata = metadata.entrySet().stream()   // :104 继承父 metadata
    .filter(e -> e.getKey() != null && e.getValue() != null)
    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)); // :109
enhancedMetadata.put("parent_document_id", originalId);   // :111 ★自动加
enhancedMetadata.put("chunk_index", chunkIndex);          // :112 ★自动加
enhancedMetadata.put("total_chunks", chunks.size());      // :113 ★自动加
```

**设计要点**：所以正确做法是**先把 `tenant_id`/`doc_type` 放进原始 Document，再切块**——权限标签会自动遗传到每个切片，框架还顺手帮你记下"这是第几块、总共几块、来自哪篇文档"（调试和溯源极其有用）。反过来"先切块再逐个塞标签"也能用，但代码啰嗦且容易漏。这个"元数据随切片继承"的机制，是后面权限预过滤能成立的基石：没有它，切片就是无主孤儿，过滤无从谈起。

---

## 二、向量化：EmbeddingModel 与 DashScopeEmbeddingModel

### 2.1 接口设计：一个极简抽象

`EmbeddingModel.java:39` 的方法族：

```java
public interface EmbeddingModel extends Model<EmbeddingRequest, EmbeddingResponse> {
    EmbeddingResponse call(EmbeddingRequest request);       // 核心：批量请求
    default float[] embed(String text) { ... }             // :49 便捷：单文本
    float[] embed(Document document);                      // 抽象：文档
    default List<float[]> embed(List<String> texts) { ... }// 批量
    default int dimensions() { return embed("Test String").length; } // :137
}
```

**设计要点**：真正要实现的只有 `call(EmbeddingRequest)` 和 `embed(Document)`，其余都是 default 便捷方法。`embed(String):49-53` 内部就是把单文本包成 `List.of(text)` 走批量，再取第一个结果。`dimensions():137-139` 更取巧——直接 embed 一个测试串量长度。这意味着**自定义 mock Embedding 极其便宜**：只要能对这些方法给出确定性向量，就能骗过整个 VectorStore 链路。这正是我们离线实测能成立的原因。

### 2.2 真实实现：DashScopeEmbeddingModel（生产用）

类声明 `DashScopeEmbeddingModel.java:64`：`public class DashScopeEmbeddingModel extends AbstractEmbeddingModel`。

构造器族在 `:102-140`，最常用的是：

```java
new DashScopeEmbeddingModel(dashScopeApi)                    // :102 用默认 options
new DashScopeEmbeddingModel(dashScopeApi, metadataMode,
                            dashScopeEmbeddingOptions, retryTemplate) // :124
```

也有 Builder（`:330-379`）：`.dashScopeApi(...).model(...).textType(...).build()`。默认模型 `DashScopeApi.DEFAULT_EMBEDDING_MODEL`（`:109`），默认文本类型 `DEFAULT_EMBEDDING_TEXT_TYPE`（`:110`）——注意 Embedding 区分"文档文本"和"查询文本"两种 textType（text-embedding-v3 的支持），文档入库和查询要用不同类型，这是很多"检索不准"案例的根因。

`embed(Document)` 在 `:140-142`：

```java
public float[] embed(Document document) {
    return this.embed(document.getFormattedContent(this.metadataMode));
}
```

**设计要点**：`metadataMode` 决定嵌入时**是否把 metadata 拼进文本**。这直接影响权限字段会不会污染向量——如果 metadata 里有 `tenant_id=t1` 且被拼进 embedding 文本，那相同内容的文档在不同租户下向量会不同。实践中一般用 `MetadataMode.NONE`（只嵌正文），权限靠过滤而非靠向量。

### 2.3 参数机理：为什么要归一化

向量入库前通常做 L2 归一化，因为余弦相似度 `cos(A,B) = A·B / (|A||B|)`，归一化后 `|A|=|B|=1`，相似度退化为纯点积，计算更快、数值更稳。我们的 mock Embedding 里对 bigram 计数向量做了 L2 归一化；DashScope 返回的向量通常也已是单位向量。这是 `SimpleVectorStore.EmbeddingMath.cosineSimilarity` 的前置假设。

> 面试话术：EmbeddingModel 是把文本映射到高维向量的抽象，Spring AI 里只需实现 call 和 embed(Document)；DashScopeEmbeddingModel 用百炼 text-embedding 模型，区分 document/query 两种 textType；向量做 L2 归一化后余弦相似度等价于点积。

---

## 三、入库：VectorStore.add() 里藏了什么

### 3.1 是什么

`VectorStore.java` 是统一接口，本地实测用内存实现 `SimpleVectorStore`，生产用 pgvector。

```java
public interface VectorStore extends DocumentWriter, VectorStoreRetriever {
    void add(List<Document>);                              // 核心写入
    void delete(List<String>);
    void delete(Filter.Expression);
    ...
}
```

### 3.2 源码证据：add 会自动做 Embedding

`SimpleVectorStore.doAdd()` 在 `:115-127`：

```java
for (Document document : documents) {
    float[] embedding = this.embeddingModel.embed(document);   // :125 ★自动向量化
    SimpleVectorStoreContent storeContent = new SimpleVectorStoreContent(
        document.getId(),
        Objects.requireNonNullElse(document.getText(), ""),
        document.getMetadata(),                                  // :127 ★元数据一并保存
        embedding);
    ...
}
```

**两个设计要点**（都是新手容易搞错的地方）：

1. **你不用手动 embed 再 set**。`add(documents)` 内部逐个调 `embeddingModel.embed(document)`（`:125`）。所以 Demo 里把 Document 直接丢进 `store.add(chunks)` 就够了。想当然地先 embed 再塞进去，反而可能重复向量化。
2. **metadata 和向量一起存**（`:126-127`）。`SimpleVectorStoreContent` 把 text/metadata/embedding 打包存进 `ConcurrentHashMap`（`:98`）。这就是"切片带权限标签"能在检索时被过滤的物理基础——标签跟着向量一起进了库。

类注释 `:60-68` 还点明：底层是 `ConcurrentHashMap`，相似度用 cosine，过滤用 `SimpleVectorStoreFilterExpressionEvaluator`。

### 3.3 pgvector 生产映射（为什么本地实测用它替代）

生产的 `PgVectorStore` 把向量和 metadata 存进 Postgres 的 `vector(1024)` 列。本项目 `docs/docker/init.sql` 已备好表：

```sql
CREATE TABLE document_chunk (
  id BIGSERIAL PRIMARY KEY,
  doc_id TEXT, tenant_id TEXT NOT NULL, kb_id TEXT,
  doc_type TEXT DEFAULT 'GENERAL',
  content TEXT, embedding vector(1024),
  ...
);
CREATE INDEX idx_chunk_embedding ON document_chunk USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_chunk_prefilter ON document_chunk (tenant_id, kb_id, doc_type);
```

**关键设计**：`idx_chunk_prefilter` 这个普通 B-tree 索引，就是为权限预过滤服务的——先按 `(tenant_id, kb_id, doc_type)` 用 B-tree 筛出小集合，再用 HNSW 向量索引在集合内找最近邻。`SimpleVectorStore` 没有索引（全表 scan + 内存算 cosine），但**过滤与检索的先后顺序逻辑完全一致**，所以用它在本地讲清原理、跑通代码，迁移到 pgvector 时业务逻辑一行不改。

---

## 四、权限预过滤：Filter.Expression 如何先于相似度生效

### 4.1 核心机理（全文最重要的一段）

`SimpleVectorStore.doSimilaritySearch()` 在 `:150-168`：

```java
public List<Document> doSimilaritySearch(SearchRequest request) {
    float[] userQueryEmbedding = getUserQueryEmbedding(request.getQuery());  // :151
    return this.store.values()
        .stream()
        .filter(document -> doFilterPredicate(request.getFilterExpression()).test(document))  // :154 ★先过滤
        .map(content -> content.toDocument(
              EmbeddingMath.cosineSimilarity(userQueryEmbedding, content.getEmbedding())))     // :155 再算相似度
        ...
}
```

注意 **filter 在 map 之前**（`:154` 早于 `:155`）。流式处理里，`.filter()` 会先把不满足权限的条目丢弃，`.map()` 里的余弦相似度**根本不会对被过滤掉的文档计算**。这就是"预过滤"三个字的源码级含义——不是"检索完再筛结果"（那是 post-filter，会导致 topK 不足），而是"筛完候选集再检索"。

`doFilterPredicate()`（`:163-168`）更简单：

```java
if (filterExpression == null) return document -> true;   // :164-165 无过滤=全放行（危险！）
return document -> this.filterExpressionEvaluator
                        .evaluate(filterExpression, document.getMetadata());  // :167
```

**设计要点**：null 过滤条件时**全部放行**（`:165`）——这就是为什么忘了传 filter 会静默地越权，不会报错。实测场景1正是这个"危险对照"。

### 4.2 FilterExpressionBuilder：类型安全的过滤表达式

`FilterExpressionBuilder` 提供链式 API：

```java
FilterExpressionBuilder b = new FilterExpressionBuilder();
b.eq("tenant_id", "t1")                              // 单条件
 b.and(b.eq("tenant_id","t1"), b.eq("doc_type","PUBLIC"))  // AND 组合
 .build();                                            // → Filter.Expression
```

源码核验：`eq(String, Object)` 与 `and(Op, Op)` 返回内部类 `Op`（一个 record），`Op.build()` 返回 `Filter.Expression`。`and` 的签名是 `and(Op, Op)`——**参数必须是 `Op`，不是已经 `build()` 过的 Expression**，这是编译期就能看出来的坑。

`SearchRequest.Builder.filterExpression(Filter.Expression)` 接收构建好的表达式；也有 `filterExpression(String)` 重载，可以直接传字符串表达式（内部走 `FilterExpressionTextParser` 解析），但字符串版没有编译期校验，生产更推荐对象版。

### 4.3 三场景实测：为什么单条件不够

本机实测（mock embedding，query="一线城市住宿费能报多少"）：

| 场景 | filter | 返回结果 | 结论 |
|---|---|---|---|
| 1 无过滤 | 无 | t1/PUBLIC + **t2/PUBLIC** + **t1/HR_ONLY** | 跨租户 + 敏感数据全泄露 |
| 2 只过滤租户 | `tenant_id=t1` | t1/PUBLIC + **t1/HR_ONLY** | 挡住跨租户，但敏感类型仍泄露 |
| 3 租户+类型 | `tenant_id=t1 AND doc_type=PUBLIC` | 仅 t1/PUBLIC | 正确：权限内收敛 |

这个表是"权限预过滤不可省"的铁证：**只做租户隔离是不够的，文档类型（敏感级别）必须同时进过滤条件**。Day4 下午的任务原文特别强调 `tenant_id`/文档类型两个维度，正是这个道理。

### 4.4 使用场景表

| 场景 | 过滤条件 | 原因 |
|---|---|---|
| 多租户 SaaS | `tenant_id = 当前租户` | 隔离租户数据，防串库 |
| 权限分级 | `AND doc_type IN (用户可见类型)` | 防敏感文档泄露 |
| 知识库范围 | `AND kb_id = 当前知识库` | 限定检索范围 |
| 时效过滤 | `AND status = 'ACTIVE'` | 只检索生效文档 |

> 面试话术：权限预过滤用 Filter.Expression 构造条件，传给 SearchRequest；源码里 SimpleVectorStore 是先 filter 候选集再算 cosine 相似度，所以被过滤的文档根本不参与向量计算，保证 topK 全在权限内。 forgetting filter 会全放行——所以要用代码审查/测试兜底。

---

## 五、对应到工程能力的取值点

| 工程能力 | 本文对应模块 | 面试能讲的点 |
|---|---|---|
| 知识库入库脚本 | TokenTextSplitter + EmbeddingModel + VectorStore.add | 滑动窗口分块、metadata 继承、add 自动向量化 |
| 带过滤的检索 | SearchRequest.filterExpression + FilterExpressionBuilder | 预过滤先于相似度、双维度过滤、null 全放行风险 |
| 生产迁移 | SimpleVectorStore → PgVectorStore | 业务逻辑不变，索引分工（B-tree 预过滤 + HNSW 向量） |

---

## 六、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| EmbeddingModel 接口 + embed(String) 便捷方法 | `EmbeddingModel.java:39,49-53` |
| dimensions() 默认实现（embed 测试串量长度） | `EmbeddingModel.java:137-139` |
| DashScopeEmbeddingModel 类声明 | `DashScopeEmbeddingModel.java:64` |
| 构造器族（默认 options / 全参 / Builder） | `DashScopeEmbeddingModel.java:102,124,330-379` |
| embed(Document) 用 metadataMode 格式化 | `DashScopeEmbeddingModel.java:140-142` |
| TokenTextSplitter 继承 TextSplitter | `TokenTextSplitter.java:39` |
| 构造器断言（含 overlap < chunkSize） | `TokenTextSplitter.java:129-136` |
| splitText → doSplit 入口 | `TokenTextSplitter.java:152-153,166-168` |
| 短文本单块返回 | `TokenTextSplitter.java:191-198` |
| 滑动窗口 + 标点优化 optimizeChunkBoundary | `TokenTextSplitter.java:203-219` |
| **overlap 数学本质 advance=max(1, count-overlap)** | `TokenTextSplitter.java:225-227` |
| 最后一块不在标点截断 | `TokenTextSplitter.java:216-218,229-236` |
| Builder withChunkSize/withChunkOverlap | `TokenTextSplitter.java:330-338` |
| **切块继承父 metadata + 自动加 chunk_index 等** | `TextSplitter.java:104-113` |
| SimpleVectorStore 底层 ConcurrentHashMap | `SimpleVectorStore.java:60-68,98` |
| **add 自动调用 embeddingModel.embed + 存 metadata** | `SimpleVectorStore.java:115-127`（embed :125，metadata :127） |
| **先 filter 再算 cosine（预过滤核心）** | `SimpleVectorStore.java:150-168` |
| null 过滤条件全放行（危险） | `SimpleVectorStore.java:163-165` |
| Filter.Expression 求值入口 | `SimpleVectorStore.java:167` |
| FilterExpressionBuilder.eq / and / Op.build | `FilterExpressionBuilder.java`（javap 核验） |
| SearchRequest.Builder.filterExpression 重载 | `SearchRequest.java`（javap 核验） |
| 生产表结构（tenant_id/doc_type/双索引） | 项目 `docs/docker/init.sql` |

---

## 七、排错复盘（实测踩坑）

1. **中文编译报"GBK 的不可映射字符"**：Maven 默认按平台 GBK 编译，源码含中文注释/文本就炸。解法：`pom.xml` 加 `<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>`。这是一个每次新建 Maven 工程都该先配的属性。
2. **`chunkSize=20` 中文切得极碎（54 块，每块几个字）**：因为 token ≠ 字符，中文一字≈1~2 token。解法：中文场景 chunkSize 放大到 100~200 起步，实测观察切片内容再调。
3. **误以为要手动 embed 再 set**：`SimpleVectorStore.doAdd():125` 已自动向量化，手动 set 无意义（Document 也没有 setEmbedding 的公开便捷路径）。解法：直接 `store.add(chunks)`。
4. **`Op.build()` 与 `and(Op,Op)` 参数类型**：`and` 要的是 `Op`，不是 `build()` 后的 `Expression`。解法：在 `and(...)` 里传 `b.eq(...)` 原始返回值，最后统一 `.build()`。
5. **控制台中文乱码（bash 终端）**：`java -Dfile.encoding=UTF-8` 已设，但 bash 终端按 GBK 解码显示。解法：输出重定向到文件再用 UTF-8 工具查看；乱码是显示层问题，不影响程序逻辑与检索结果。
