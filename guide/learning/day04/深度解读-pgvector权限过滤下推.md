# 深度解读 · pgvector 权限预过滤：从 Filter 表达式到下推 SQL

> 本篇是 Day4 下午生产版的原理文档，配合 `README-下午-生产版.md` 动手主线阅读。
> **源码一律来自本地 `*-sources.jar` 解包 + `javap` 核验，带 `文件:行号` 证据，不凭记忆编。**
> 版本：Spring AI 2.1.0 / spring-ai-pgvector-store 2.1.0 / PostgreSQL 16 + pgvector 1.0.0。

---

## 0. 一句话结论

Day4 上午我们在内存里用 `SimpleVectorStore` 证明了"过滤发生在相似度计算之前"；下午把同一套 `Filter.Expression` 换成 `PgVectorStore`，**过滤从 Java 的 Stream.filter 变成了数据库的 SQL WHERE 谓词，在数据库层、距离计算之前执行**——这就是生产级权限预过滤。

> **本次实现与上午 mock 版完全分离、零复用**（用户明确要求）：生产版是独立包 `com.ai.kb.rag.prod` 里的三个新类
> （`ProdPgVectorConfig` / `ProdRagIngestPipeline` / `ProdRagQueryController`），不 import 上午任何类；
> Bean 名加 `prod` 前缀、URL 走 `/rag-prod/*`、独立表 `day04_vector_store`、`@Profile("prod")` 隔离。
> 上午的 `RagConfig`/`MockEmbeddingModel`/`RagIngestPipeline`/`RagQueryController` 一行没动，两套代码在同一工程共存。
> 下文讲"业务代码不变"是指**过滤表达式这套 API 语义不变**（`Filter.Expression` 通用），不是指复用了上午的 Java 类。
>
> 另外三处生产版比上午文档更严谨：① 查询用 `queryEmbed` 预编码 + `similaritySearch(float[], request)` 重载，保证 query/document textType 同空间；
> ② 自建 `JdbcTemplate`（主工程是 `spring-boot-starter` 非 `starter-jdbc`，Boot 不自动装配）；
> ③ 模型名走 `embedding.model` 配置（`@Value` + `DashScopeEmbeddingOptions.builder().model(model)`），
> 换模型不改 Java；本机实测 `qwen3.7-text-embedding-flash` 输出仍为 1024 维，与 `vector(1024)` 一致。

---

## 1. 四件套总览

| 维度 | 内容 |
|---|---|
| **设计原理** | 权限过滤下推到数据库：把 `tenant_id`/`doc_type` 条件编译成 SQL 谓词，与向量距离条件放进同一个 WHERE，让数据库先按 B-tree 索引裁掉无权数据，再对剩下的算向量距离 |
| **真实源码** | `PgVectorStore.java`、`PgVectorFilterExpressionConverter.java`（sources.jar 解包） |
| **参数机理** | `PgVectorStore.builder()` 的 `idType`/`dimensions`/`initializeSchema`；Filter 表达式的 `eq`/`and` → JSONPath 运算符 |
| **使用场景** | 多租户知识库、按文档密级隔离、任何"检索前必须先缩权限范围"的 RAG 系统 |

---

## 2. 设计原理：为什么必须"下推到数据库"

### 2.1 内存过滤 vs 数据库下推

上午的 `SimpleVectorStore.similaritySearch`（`SimpleVectorStore.java:150-168`）是这样：

```java
// 上午：先把所有向量都算完相似度，再用 Stream.filter 过滤
return storeContent.entrySet().stream()
    .filter(doFilterPredicate(request.getFilterExpression()))  // :154 过滤
    .map(e -> ... cosine ... )                                 // :155 才算距离
```

问题：**内存版要把全库向量都加载进内存、逐个算距离**——数据量大时不可扩展，而且过滤是"算完之后再筛"，浪费计算。

下午的 `PgVectorStore.searchByEmbedding`（`PgVectorStore.java:485-502`）把过滤下推给数据库：

```java
String nativeFilterExpression = (request.getFilterExpression() != null)
        ? this.filterExpressionConverter.convertExpression(request.getFilterExpression()) : "";  // :487-488
String jsonPathFilter = "";
if (StringUtils.hasText(nativeFilterExpression)) {
    jsonPathFilter = " AND " + nativeFilterExpression + " ";   // :493 拼成 SQL 片段
}
return this.jdbcTemplate.query(
        String.format(this.getDistanceType().similaritySearchSqlTemplate,
                this.embeddingFieldName, getFullyQualifiedTableName(), jsonPathFilter),  // :499-500
        this.documentRowMapper, queryEmbedding, queryEmbedding, distance, request.getTopK());
```

**关键**：过滤条件作为 `%3$s` 注入 SQL 模板。看 COSINE 模板（`PgVectorStore.java:780`）：

```java
COSINE_DISTANCE("<=>", "vector_cosine_ops",
    "SELECT *, %1$s <=> ? AS distance FROM %2$s WHERE %1$s <=> ? < ? %3$s ORDER BY distance LIMIT ? ");
```

展开后（本项目实测打印的真实 SQL 谓词）：

```sql
SELECT *, embedding <=> ? AS distance
FROM public.day04_vector_store
WHERE embedding <=> ? < 阈值
  AND metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath
ORDER BY distance LIMIT 5
```

**过滤谓词和距离条件在同一个 WHERE 里**——数据库优化器可以先用 `metadata` 的 GIN/B-tree 索引裁掉无权行，再对剩余行算 `<=>` 距离。无权数据根本不参与向量计算。这是"权限预过滤"在生产级向量库里的物理实现。

### 2.2 实测打印的下推谓词（本机真跑结果）

```
===== Filter 下推 SQL 谓词 =====
metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath
(完整 WHERE: embedding <=> ? < 阈值 AND metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath)
```

这不是我手写的——是 `PgVectorFilterExpressionConverter.convertExpression(both)` 的真实返回值，实测直接打印。

---

## 3. 源码解读：Filter 表达式如何编译成 JSONPath 谓词

### 3.1 入口：convertExpression

`PgVectorFilterExpressionConverter.java:116-120`：

```java
@Override
public String convertExpression(Expression expression) {
    String jsonPath = super.convertExpression(expression);          // :118 先转成 JSONPath 表达式
    return quoteIdentifier(this.metadataColumn) + "::jsonb @@ '"    // :119
            + jsonPath + "'::jsonpath";
}
```

`super.convertExpression`（`AbstractFilterExpressionConverter`）递归遍历表达式树，把每个节点交给本类的 `doXxx` 方法。本类负责三个关键转换：

### 3.2 key 转成 JSONPath 字段

`PgVectorFilterExpressionConverter.java:137-144`：

```java
@Override
protected void doKey(Key key, StringBuilder context) {
    StringBuilder jsonKey = new StringBuilder();
    emitJsonValue(key.key(), jsonKey);                              // :139
    context.append("$.").append(jsonKey.toString().replace("'", "''"));  // :143 → $."tenant_id"
}
```

所以 `eq("tenant_id", ...)` 的 key 变成 JSONPath 的 `$.tenant_id`。

### 3.3 运算符映射

`PgVectorFilterExpressionConverter.java:102-114`：

```java
private String getOperationSymbol(Expression exp) {
    return switch (exp.type()) {
        case AND -> " && ";    // :104
        case OR  -> " || ";
        case EQ  -> " == ";    // :106
        case NE  -> " != ";
        ...
    };
}
```

`EQ → ==`、`AND → &&`。所以：

```java
b.and(b.eq("tenant_id", "t1"), b.eq("doc_type", "PUBLIC")).build()
```

被编译成 JSONPath：

```
$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"
```

再被 `:119` 包成 SQL 谓词 `metadata::jsonb @@ '...'::jsonpath`。

### 3.4 PG 侧执行：`@@` 是什么

`@@` 是 PostgreSQL 的 **jsonpath 匹配运算符**（`metadata::jsonb @@ 'jsonpath'::jsonpath`）：把每行文档的 `metadata` 当 JSONB，用 JSONPath 表达式求值，返回 true/false。这是 PG 原生能力，配合 `metadata` 上的 GIN 索引可以高效过滤。

**对比上午**：`SimpleVectorStore` 用 Java `Predicate` 在内存里 filter；下午用 PG 的 `@@` 在数据库里 filter。表达式对象 `Filter.Expression` 是同一个，只是 converter 不同——这就是"业务代码不变"的根本原因。

---

## 4. 参数机理：PgVectorStore.builder() 关键配置

源码 `PgVectorStore.java:847-973`（Builder），逐条讲今天用到的：

| 参数 | 方法签名 | 作用 | 机理 / 本 demo 取值 |
|---|---|---|---|
| `jdbcTemplate` | `builder(jdbcTemplate, embeddingModel)` `:306` | 数据库访问 | 必传，承载连接与 SQL 执行 |
| `vectorTableName` | `.vectorTableName(String)` `:888` | 向量表名 | 本 demo `day04_vector_store`（独立表，不碰业务表 `document_chunk`） |
| `idType` | `.idType(PgIdType)` `:893` | 主键类型 | **默认 UUID**（`:169`），业务 id 是 `doc-A` 字符串必须改 `TEXT`，否则报 `Invalid UUID string`（实测踩坑） |
| `dimensions` | `.dimensions(int)` `:903` | 向量维度 | 本 demo 1024，匹配实测模型输出和表 `vector(1024)` |
| `initializeSchema` | `.initializeSchema(boolean)` `:923` | 是否自动建表 | true 时 `afterPropertiesSet()` 建表（`:554-589`），本 demo 用 |

### 4.1 维度自动推断（不用手动填也行）

`PgVectorStore.java:675-691`：

```java
int embeddingDimensions() {
    if (this.dimensions > 0) return this.dimensions;              // :677 手动设置优先
    try {
        int embeddingDimensions = this.embeddingModel.dimensions(); // :682 否则问 Embedding 模型
        if (embeddingDimensions > 0) return embeddingDimensions;
    } catch (Exception e) { ... }
    return OPENAI_EMBEDDING_DIMENSION_SIZE;                        // :691 兜底 1536
}
```

原生 `DashScopeEmbeddingModel.dimensions()`（`:302-308`）查模型映射表，`text-embedding-v3` 返回 1024，所以即使不写 `.dimensions(1024)` 也能推断对。但显式写上更清晰，面试能讲清"维度从哪来"。

### 4.2 建表 SQL（initializeSchema=true 时）

`PgVectorStore.java:570-589`：

```java
if (!this.schemaValidator.isTableExists(this.schemaName, this.vectorTableName)) {
    int createdDimensions = this.embeddingDimensions();
    this.jdbcTemplate.execute(String.format("""
            CREATE TABLE IF NOT EXISTS %s (
                id %s PRIMARY KEY,
                %s text,          -- content
                %s json,          -- metadata（jsonb 过滤的物理载体）
                %s vector(%d)     -- embedding
            )
            """, ...));
}
if (this.createIndexMethod != PgIndexType.NONE) {
    this.jdbcTemplate.execute(String.format(
        "CREATE INDEX IF NOT EXISTS %s ON %s USING %s (%s %s)",  // :585 默认 HNSW
        ...));
}
```

**注意**：`PgVectorStore` 自己建的表是 `id/content/metadata(json)/embedding` 四列，`metadata` 是 jsonb 类型——这就是 Filter 能下推到 `metadata::jsonb @@ ...` 的物理基础。它跟项目业务表 `document_chunk`（tenant_id 是独立列）是**两套设计**：框架标准表用 jsonb 存所有元数据，灵活；业务表用独立列，便于和其他系统对接。本 demo 用框架标准表，最省事且能完整演示下推。

### 4.3 一个 Spring 生命周期坑（实测踩到）

`PgVectorStore` 实现了 `InitializingBean`，建表逻辑在 `afterPropertiesSet()`（`:529`）。

- **主工程用 `@Bean`**：Spring 容器自动调用 `afterPropertiesSet()`，无需手动。
- **临时工程纯 Java `new`**：不会自动调用，必须手动 `store.afterPropertiesSet()`，否则报 `关系 "...day04_vector_store" 不存在`。

这是"框架托管 vs 手动 new"的经典差异，值得记进笔记。

---

## 5. 参数机理：原生 DashScopeEmbeddingModel 与 MaaS 端点适配

### 5.1 为什么要区分 text_type

DashScope 的 text-embedding 系列对入库文本和查询文本用不同的编码（text_type=document / query）。检索时：**文档用 document 编码入库，用户问题用 query 编码查询**，两边在同一向量空间才可比较。混用是"检索不准"的常见根因。

框架里 `EmbeddingTextType` 枚举（`DashScopeModel.java:245-255`）就两个值：`QUERY("query")`、`DOCUMENT("document")`。通过 `DashScopeEmbeddingOptions.builder().textType(...)` 设置（`:200`）。

### 5.2 原生 API 的关键：baseUrl 指向 MaaS 专属实例

你的 `.env` 里配的是 MaaS 专属端点：

```
EMBEDDING_API_URL=https://llm-xxx.cn-beijing.maas.aliyuncs.com/compatible-mode/v1
EMBEDDING_API_KEY=***    # MaaS 专属 Key
```

这里有两个实测得出的关键结论：

1. **公共端点不认你的 Key**：实测 `dashscope.aliyuncs.com` + 此 Key 报 `InvalidApiKey`——Key 只在 MaaS 实例上有效。所以不能直接用 `DashScopeApi.builder().build()` 的默认 baseUrl（默认 `https://dashscope.aliyuncs.com`，`DashScopeApiConstants.java:47`）。

2. **MaaS 端点同时支持两种协议**（实测）：
   - OpenAI 兼容：`POST {base}/compatible-mode/v1/embeddings`，body `{"model":...,"input":"..."}`
   - DashScope 原生：`POST {base}/api/v1/services/embeddings/text-embedding/text-embedding`，body `{"model":...,"input":{"texts":[...]}}`

原生 `DashScopeEmbeddingModel` 走的是后者（原生路径常量 `TEXT_EMBEDDING_RESTFUL_URL = /api/v1/services/embeddings/text-embedding/text-embedding`，`DashScopeApiConstants.java:53`）。所以只要把 baseUrl 剥到实例根（`DashScopeApi.builder().baseUrl(maasBaseUrl())`，`:799`），框架就会自己拼原生路径、用原生协议调用——**无需自写 HTTP 客户端**。

剥后缀的逻辑：

```java
embUrl.replaceAll("/compatible-mode/v1/?$", "").replaceAll("/+$", "")
// https://.../compatible-mode/v1  →  https://...
```

### 5.3 原生 API 的构造与 textType 切换

```java
DashScopeApi api = DashScopeApi.builder().baseUrl(maasBaseUrl()).apiKey(key).build();       // :799, :815
DashScopeEmbeddingModel docEmbed = DashScopeEmbeddingModel.builder()
        .dashScopeApi(api)
        .defaultOptions(DashScopeEmbeddingOptions.builder()
                .model(model).textType("document").build())          // model 来自 embedding.model 配置
                .build();
        DashScopeEmbeddingModel queryEmbed = docEmbed.mutate()                                     // :313-315
                .defaultOptions(DashScopeEmbeddingOptions.builder()
                        .model(model).textType("query").build())
        .build();
```

`mutate()`（`:313-315`）是框架提供的"复制当前配置再改"方法，用来把 document 实例切成 query 版本，避免重复构造 DashScopeApi。

### 5.4 维度

`DashScopeEmbeddingModel.java:80-82`（源码）的 `KNOWN_EMBEDDING_DIMENSIONS` 映射：`embedding-v3`/`v4` = 1024 维。`dimensions()`（`:302-308`）查这个表自动推断（未知模型可能推断不出，所以本 demo 显式写 `.dimensions(1024)`）。本项目 `EMBEDDING_MODEL=qwen3.7-text-embedding-flash` 实测输出 1024 维（`SELECT vector_dims(embedding)` 确认为 1024），与表 `vector(1024)` 一致。**维度不匹配是 pgvector 写入报错的高频坑**——换模型后务必重新确认输出维度 = 表的向量维度。

---

## 6. 使用场景与决策

### 6.1 什么时候用 pgvector 而不是内存版

| 场景 | 选择 |
|---|---|
| 本地跑通逻辑、教学 demo、数据量小 | `SimpleVectorStore`（零依赖、快） |
| 生产、数据量大、多租户、要持久化 | `PgVectorStore`（下推过滤、索引加速、可扩展） |

两者共用 `VectorStore` 接口和 `Filter.Expression`，**切换只换 Bean，不换业务代码**——这正是 Day4 上午先用 mock 跑通的价值。

### 6.2 权限预过滤的正确姿势

1. **权限标签进 metadata**：灌库时把 `tenant_id`/`doc_type` 放进 `Document.metadata`（上午已讲：切块会继承）。
2. **检索时构造 Filter.Expression**：`b.and(b.eq("tenant_id", t), b.eq("doc_type", d)).build()`。
3. **放进 SearchRequest**：`SearchRequest.builder().filterExpression(f)...`，交给 VectorStore 下推。
4. **绝不省略过滤**：无过滤接口（`/search-unsafe`）只作危险对照，生产必须强制注入 tenant 条件。

### 6.3 索引分工（生产调优）

项目业务表 `document_chunk` 已有两个索引（`docs/docker/init.sql`）：

```sql
CREATE INDEX idx_chunk_embedding ON document_chunk USING hnsw (embedding vector_cosine_ops);  -- 向量检索
CREATE INDEX idx_chunk_prefilter ON document_chunk (tenant_id, kb_id, doc_type);              -- 权限预过滤
```

**分工**：`hnsw` 加速"谁的向量最像"，B-tree 加速"谁有权看"。权限预过滤先用 B-tree 缩小候选集，再在候选集里用 HNSW 找最近邻——两个索引各司其职，这就是生产级 RAG 检索的性能基础。

---

## 7. 实测验证记录（本机真跑）

环境：Postgres 原生（5432 监听）、pgvector 1.0.0、`knowledge_base` 库、独立表 `day04_vector_store`、**原生 `DashScopeEmbeddingModel`（baseUrl 指向 MaaS、`EMBEDDING_MODEL=qwen3.7-text-embedding-flash`，实测 1024 维）**。

| 场景 | Filter | 返回 | 结论 |
|---|---|---|---|
| 1 无过滤 | null | doc-C(t2, 0.6499)、doc-A(t1, 0.6297)、doc-B(t1/HR_ONLY, 0.3069) | **泄露跨租户 + 敏感数据**，且 t2 数据 score 最高最危险 |
| 2 只过滤 tenant | `eq("tenant_id","t1")` | doc-A、doc-B | 挡住 t2，但 HR 薪酬仍泄露 |
| 3 双过滤 | `and(eq tenant, eq doc_type)` | 仅 doc-A | **正确**：只在权限内召回 |

附加确认：业务表 `document_chunk` 仍为 126 条，未污染；下推谓词实测打印 `metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath`。

**核心现象**：场景1 里 doc-C（t2 租户）score 0.6499 高于 doc-A（t1 自己）0.6297——如果按"最相似"取第一条，用户会拿到别的租户的制度。**这就是为什么权限预过滤一天都不能省，而且必须在算相似度之前做。**

> 分数随 Embedding 模型变化，但"无过滤泄露 t2+HR / 单过滤仍泄露 HR / 双过滤收敛"的结论不随模型改变。

---

## 8. 证据索引表（file:line）

| 结论 | 源码位置 |
|---|---|
| PgVectorStore 实现 InitializingBean，建表在 afterPropertiesSet | `PgVectorStore.java:161, 529` |
| builder 入口 | `PgVectorStore.java:306` |
| Filter 表达式转 SQL 片段并拼入检索 | `PgVectorStore.java:487-501` |
| COSINE 检索 SQL 模板（过滤在 WHERE 内、距离之前） | `PgVectorStore.java:780` |
| 默认 idType=UUID（业务字符串 id 要改 TEXT） | `PgVectorStore.java:169, 755` |
| 建表 SQL（content/metadata json/embedding vector） | `PgVectorStore.java:570-589` |
| 维度自动推断（手动 > 模型 dimensions() > 1536 兜底） | `PgVectorStore.java:675-691` |
| HNSW 默认索引 | `PgVectorStore.java:584-589, 865` |
| doAdd 自动向量化 | `PgVectorStore.java:311-312` |
| Filter → JSONPath 谓词 `metadata::jsonb @@ '...'::jsonpath` | `PgVectorFilterExpressionConverter.java:116-120` |
| key → `$.tenant_id` | `PgVectorFilterExpressionConverter.java:137-144` |
| AND→&&、EQ→== 运算符映射 | `PgVectorFilterExpressionConverter.java:102-114` |
| embedding-v3/v4 = 1024 维 | `DashScopeEmbeddingModel.java:80-82` |
| DashScopeEmbeddingModel.dimensions() | `DashScopeEmbeddingModel.java:302-308` |
| DashScopeEmbeddingModel.builder() / mutate() | `DashScopeEmbeddingModel.java:322-324, 313-315` |
| DashScopeApi.builder().baseUrl() / apiKey()（MaaS 适配入口） | `DashScopeApi.java:799, 815` |
| DashScope 默认 baseUrl / 原生 embedding 路径 | `DashScopeApiConstants.java:47, 53` |
| textType 参数（document/query） | `DashScopeEmbeddingOptions.java:200`；`DashScopeModel.java:245-255` |
| 模型名走配置（`@Value` + `.model(model)`） | 本项目 `ProdPgVectorConfig.java:40, 83, 95`；`application.yml:16` |
| 项目表向量维度/预过滤索引 | `docs/docker/init.sql`（`document_chunk`） |

> 所有 file:line 来自 `E:/repo` 下对应 `*-sources.jar` 解包源码，实测前用 `javap` 与 `sed -n` 逐条回查过。
