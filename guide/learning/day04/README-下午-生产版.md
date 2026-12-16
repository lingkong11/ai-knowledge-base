# Day4 下午 · 权限预过滤生产版（原生 API + pgvector，与 mock 完全分离）

> 上午我们用 mock + 内存向量库（`SimpleVectorStore`）跑通了权限预过滤的原理。
> 下午是**完全独立的一套生产实现**：Spring AI Alibaba 原生 `DashScopeEmbeddingModel` + 真实 pgvector。
>
> **关键设计：与上午 mock 版完全分离、零复用。** 上午的类（`/rag/*`、`RagConfig`、`MockEmbeddingModel`、`RagIngestPipeline`）一行没动；
> 生产版是独立包 `com.ai.kb.rag.prod` 里的三个新类，Bean 名、URL、数据表、Profile 四个维度都不重叠，两者可在同一工程共存。
>
> 原理篇：[深度解读-pgvector权限过滤下推.md](./深度解读-pgvector权限过滤下推.md)（源码 file:line 证据链）

---

## 今天要拿到的三样东西

1. 用框架**原生 API**（`DashScopeEmbeddingModel`）接真实 Embedding——不自己写 HTTP 客户端
2. 一个 pgvector 向量库（连本机 Postgres，独立表 `day04_vector_store`，不碰业务数据）
3. 亲眼看到权限过滤**下推成 SQL**，以及三场景的越权/收敛对比

**耗时预估**：敲 3 个新类 + 加依赖 + 改 yml，约 35 分钟。全程用已有环境变量，Key 不写进代码。

---

## 前置确认（已帮你核对过，直接用）

| 项 | 状态 | 值 |
|---|---|---|
| Postgres | ✅ 原生运行 | localhost:5432 / 库 `knowledge_base` / 用户 `postgres` |
| pgvector 扩展 | ✅ 已启用 | version 1.0.0 |
| Embedding 端点 | ✅ 实测可调 | MaaS 端点 + 模型走 `EMBEDDING_MODEL`（实测 `qwen3.7-text-embedding-flash`），**1024 维** |
| 依赖 | ✅ 本地仓库齐 | `spring-ai-pgvector-store:2.1.0`、`spring-ai-alibaba-dashscope:2.1.0.1` |
| 业务表 | ✅ 不碰 | `document_chunk` 现有 126 条，我们用独立表 |

**一个关键架构点**（决定了为什么能直接用原生 API）：
你的 Key 是 MaaS 专属实例的，对公共 `dashscope.aliyuncs.com` 无效（实测报 `InvalidApiKey`）。但原生 `DashScopeApi.builder()` 有 `baseUrl()` 方法（源码 `:799`），可以把它指向你的 MaaS 端点。MaaS 端点同时支持 OpenAI 兼容格式和 DashScope 原生格式（`/api/v1/services/embeddings/text-embedding/text-embedding`，`input.texts`）。原生 `DashScopeEmbeddingModel` 走后者——所以把 baseUrl 指过去就能无缝用原生 API，无需自写 HTTP 客户端。（实测验证，详见深度解读 §5）

---

## 与上午 mock 版的分离对照表

| 维度 | 上午 mock 版 | 下午生产版（本次新增） |
|---|---|---|
| 包 | `com.ai.kb.rag` / `com.ai.kb.config` | `com.ai.kb.rag.prod`（**独立包**） |
| 配置类 | `RagConfig` | `ProdPgVectorConfig` |
| Embedding | `MockEmbeddingModel`（64维哈希） | `DashScopeEmbeddingModel`（模型走 `embedding.model` 配置，1024维） |
| 向量库 | `SimpleVectorStore`（内存） | `PgVectorStore`（Postgres 持久化） |
| 灌库管道 | `RagIngestPipeline` | `ProdRagIngestPipeline`（独立实现） |
| 检索接口 | `RagQueryController` → `/rag/search` | `ProdRagQueryController` → `/rag-prod/search` |
| Bean 名 | `mockEmbeddingModel`/`simpleVectorStore` | `prodDocEmbeddingModel`/`prodQueryEmbeddingModel`/`prodPgVectorStore`/`prodJdbcTemplate` |
| 数据表 | 内存，无表 | `day04_vector_store`（独立表） |
| Profile | 无（默认加载） | `@Profile("prod")`（激活才加载） |

> **为什么要 `@Profile("prod")`**：默认启动仍是上午的 mock 版（离线、不依赖 Key/DB，适合随时演示原理）；
> 只有加 `--spring.profiles.active=prod` 才加载生产版。这样两套代码互不干扰，一套工程两种模式。

---

## Step 0 · 加依赖（pom.xml，已完成）

`server/pom.xml` 的 `<dependencies>` 里已有：

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-pgvector-store</artifactId>
</dependency>
```

> 不写 version，BOM 管。`spring-ai-pgvector-store` 传递带入 `spring-jdbc`、`postgresql` 驱动、`pgvector` 类型库。

**验收**：`mvn compile` 通过。

---

## Step 1 · 配 application.yml（已完成）

`server/src/main/resources/application.yml` 已有两段（值走环境变量，Key 不落代码）：

```yaml
spring:
  datasource:
    url: ${SPRING_DATASOURCE_URL:jdbc:postgresql://localhost:5432/knowledge_base?stringtype=unspecified}
    username: ${POSTGRES_USER:postgres}
    password: ${POSTGRES_PASSWORD:}
    driver-class-name: org.postgresql.Driver

embedding:
  api-url: ${EMBEDDING_API_URL:}       # MaaS 端点，含 /compatible-mode/v1
  api-key: ${EMBEDDING_API_KEY:}
  model: ${EMBEDDING_MODEL:text-embedding-v3}   # 实测用 qwen3.7-text-embedding-flash
```

> `.env` 已被 `.gitignore` 忽略，不会入库。代码里会把 `embedding.api-url` 剥掉 `/compatible-mode/v1` 后缀拿 baseUrl——适配专属实例的关键一步。
> **模型可配置**：`DashScopeEmbeddingOptions.builder().model(model)` 读 `embedding.model`，换模型不用改 Java；
> 但**换了模型要确认输出维度仍是 1024**（表是 `vector(1024)`），维度不匹配是 pgvector 写入报错的高频坑。本机实测该模型为 1024 维。

---

## Step 2 · 生产版配置类（3 个核心 Bean + JdbcTemplate）

新建 `server/src/main/java/com/ai/kb/rag/prod/ProdPgVectorConfig.java`：

```java
@Configuration
@Profile("prod")            // 只在 prod profile 加载，与上午 mock 版隔离
public class ProdPgVectorConfig {

    @Value("${embedding.api-url}") String embUrl;
    @Value("${embedding.api-key}") String embKey;
    @Value("${embedding.model}") String model;      // 模型走配置，换模型不改 Java
    @Value("${spring.datasource.url}") String dbUrl;
    @Value("${spring.datasource.username}") String dbUser;
    @Value("${spring.datasource.password:}") String dbPwd;

    // ① 从兼容端点剥出实例根：.../compatible-mode/v1 → ...
    private String maasBaseUrl() {
        return embUrl.replaceAll("/compatible-mode/v1/?$", "").replaceAll("/+$", "");
    }
    private DashScopeApi dashScopeApi() {
        return DashScopeApi.builder().baseUrl(maasBaseUrl()).apiKey(embKey).build();
    }

    // ② 自建 JdbcTemplate：主工程用 spring-boot-starter（非 starter-jdbc），Boot 不自动装配
    @Bean("prodJdbcTemplate")
    public JdbcTemplate prodJdbcTemplate() {
        return new JdbcTemplate(new DriverManagerDataSource(dbUrl, dbUser, dbPwd));
    }

    // ③ 入库用 document 编码
    @Bean("prodDocEmbeddingModel")
    public DashScopeEmbeddingModel prodDocEmbeddingModel() {
        return DashScopeEmbeddingModel.builder()
                .dashScopeApi(dashScopeApi())
                .defaultOptions(DashScopeEmbeddingOptions.builder()
                        .model(model).textType("document").build())
                .build();
    }

    // ④ 查询用 query 编码：mutate() 复制配置只改 textType
    @Bean("prodQueryEmbeddingModel")
    public DashScopeEmbeddingModel prodQueryEmbeddingModel(
            @Qualifier("prodDocEmbeddingModel") DashScopeEmbeddingModel docEmbed) {
        return docEmbed.mutate()
                .defaultOptions(DashScopeEmbeddingOptions.builder()
                        .model(model).textType("query").build())
                .build();
    }

    // ⑤ pgvector：独立表，@Bean 由 Spring 自动触发 afterPropertiesSet 建表
    @Bean("prodPgVectorStore")
    public PgVectorStore prodPgVectorStore(
            @Qualifier("prodJdbcTemplate") JdbcTemplate jdbc,
            @Qualifier("prodDocEmbeddingModel") DashScopeEmbeddingModel docEmbed) {
        return PgVectorStore.builder(jdbc, docEmbed)
                .vectorTableName("day04_vector_store")
                .idType(PgVectorStore.PgIdType.TEXT)   // 默认UUID，doc-A字符串id必须改TEXT
                .dimensions(1024)                       // 实测模型输出 1024 维
                .initializeSchema(true)
                .build();
    }

    // ⑥ 灌库：Bean 初始化（含建表）完成后清空独立表再灌 3 份文档
    @Bean("prodSeedRunner")
    public ApplicationRunner prodSeedRunner(
            @Qualifier("prodPgVectorStore") PgVectorStore store,
            @Qualifier("prodJdbcTemplate") JdbcTemplate jdbc) {
        return args -> {
            jdbc.execute("DELETE FROM day04_vector_store");
            ProdRagIngestPipeline pipeline = new ProdRagIngestPipeline(store);
            pipeline.ingest("doc-A", "差旅制度…500元…", "t1", "PUBLIC");
            pipeline.ingest("doc-B", "薪酬保密制度…", "t1", "HR_ONLY");
            pipeline.ingest("doc-C", "差旅制度…800元…", "t2", "PUBLIC");
        };
    }
}
```

**一句话原理**：`DashScopeApi.builder().baseUrl(maasBaseUrl()).apiKey()` 是框架原生入口；`DashScopeEmbeddingModel.builder().dashScopeApi(api).defaultOptions(Options)` 配模型和 textType；`mutate()` 是框架的"复制并改配置"方法（源码 `DashScopeEmbeddingModel.java:313-315`），把 document 切成 query 版本。

---

## Step 3 · 独立灌库管道 + 检索接口

**灌库管道** `ProdRagIngestPipeline.java`（独立实现，不复用上午的 `RagIngestPipeline`）：
构造带权限标签的 Document → `TokenTextSplitter` 切块（标签自动继承）→ `store.add()` 内部自动向量化写入。
唯一的"变化"是注入的 `VectorStore` 从内存版换成 pgvector 版——但这个类本身是全新的。

**检索接口** `ProdRagQueryController.java`（`/rag-prod`，独立 URL）：

```java
@GetMapping("/search")
public String search(String q, String tenantId, String docType) {
    FilterExpressionBuilder b = new FilterExpressionBuilder();
    // docType 留空 → 只按 tenant 过滤；给了 → 双过滤
    Filter.Expression filter = (docType == null || docType.isBlank())
            ? b.eq("tenant_id", tenantId).build()
            : b.and(b.eq("tenant_id", tenantId), b.eq("doc_type", docType)).build();

    float[] queryVector = queryEmbed.embed(q);        // ★ query textType 预计算
    SearchRequest req = SearchRequest.builder()
            .query(q).topK(5).similarityThreshold(0.0)
            .filterExpression(filter).build();
    List<Document> hits = store.similaritySearch(queryVector, req);  // ★ 走 query 向量重载
    // …格式化输出
}
```

> **为什么用 `similaritySearch(float[], request)` 重载**：`PgVectorStore` 覆写了 `doSimilaritySearch(float[], ...)`（javap 核验），
> 传入预先用 queryEmbed 编码的向量，能保证查询文本用 `textType=query` 编码、入库用 `document` 编码——两者在同一向量空间，检索更准。
> 上午文档里提到这是"进阶优化"，本次生产版直接做进去了。

另两个端点：`/rag-prod/search-unsafe`（无过滤危险对照）、`/rag-prod/filter-sql`（打印下推 SQL 谓词，教学用）。

---

## Step 4 · 运行验证（三场景）

启动（激活 prod profile，环境变量从 `.env` 注入）：

```bash
cd E:/workspace/ai-knowledge-base
set -a && source .env && set +a
export SPRING_PROFILES_ACTIVE=prod SERVER_PORT=18080 JAVA_HOME=D:/Install/JDK17
java -jar server/target/day01-demo-0.0.1-SNAPSHOT.jar
```

看到日志 `Initializing PGVectorStore schema for table: day04_vector_store`、`Started KnowledgeBaseApplication`、
以及 **`[prod] 灌库完成`** 后才发请求。灌库 Runner 会先清空独立表再灌 3 份文档（要调真实 Embedding，约 1~2 秒），
这段窗口内首个请求会拿到空结果——这是正常的启动竞态，稍后重试即可。

依次请求：

```bash
# 场景1 无过滤（危险对照）
curl -s --get --data-urlencode "q=一线城市住宿费能报多少" \
  "http://localhost:18080/rag-prod/search-unsafe"

# 场景2 只过滤 tenant（docType 留空 → HR 薪酬仍会泄露）
curl -s --get --data-urlencode "q=一线城市住宿费能报多少" \
  --data-urlencode "tenantId=t1" "http://localhost:18080/rag-prod/search"

# 场景3 双过滤 tenant + doc_type（正确）
curl -s --get --data-urlencode "q=一线城市住宿费能报多少" \
  --data-urlencode "tenantId=t1" --data-urlencode "docType=PUBLIC" \
  "http://localhost:18080/rag-prod/search"

# 看过滤下推 SQL 谓词
curl -s "http://localhost:18080/rag-prod/filter-sql?tenantId=t1&docType=PUBLIC"
```

---

## Step 5 · 实测结果（本机真跑，原生 API + 真实 pgvector）

> 环境：`EMBEDDING_MODEL=qwen3.7-text-embedding-flash`（实测输出 1024 维，与 `vector(1024)` 一致），
> 原生 `DashScopeEmbeddingModel` + 真实 pgvector + 独立表。分数随模型变化，但"谁泄露、谁能挡住"的结论不变。

| 场景 | 返回 | 结论 |
|---|---|---|
| 无过滤 | doc-C(t2, 0.6499)、doc-A(t1, 0.6297)、doc-B(t1/HR_ONLY, 0.3069) | **泄露跨租户 + HR 薪酬**；且 t2 数据 score 最高，最危险 |
| 只过滤 tenant=t1 | doc-A(0.6297)、doc-B(HR_ONLY, 0.3069) | 挡住 t2，但 HR 薪酬仍泄露 |
| 双过滤 t1+PUBLIC | 仅 doc-A(0.6300) | ✅ 正确 |

下推 SQL 谓词（实测打印）：

```
metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath
```

**最值得记住的现象**：场景1 里别的租户数据（doc-C）score 0.6499 **高于**自己租户（doc-A）0.6297。若按"最相似"取第一条，用户拿到的是别人的制度——**权限预过滤必须在算相似度之前做，一天都不能省。**

**隔离验证**：业务表 `document_chunk` 实测灌库前后均为 126 条，未被污染；生产表 `day04_vector_store` 独立 3 条。

---

## 排错复盘（实测踩坑，按遇到顺序）

1. **`No qualifying bean of JdbcTemplate`**：主工程用 `spring-boot-starter`（非 `starter-jdbc`），Boot 不自动装配 JdbcTemplate。解法：生产版 Config 里 `@Bean` 自建 `new JdbcTemplate(new DriverManagerDataSource(...))`。
2. **公共 Key 报 `InvalidApiKey`**：Key 是 MaaS 专属实例的，对公共端点无效。解法：`DashScopeApi.builder().baseUrl(maasBaseUrl())` 指向实例根。
3. **`Invalid UUID string: doc-A`**：`PgVectorStore` 默认 `idType=UUID`（源码 `:169`），字符串 id 不合法。解法：`.idType(PgIdType.TEXT)`。
4. **报"关系 day04_vector_store 不存在"**：纯 Java `new` 不触发 `afterPropertiesSet()`；生产版用 `@Bean` 自动触发（本次就靠这个）。
5. **首次 curl 返回空 / 无命中**：`ApplicationRunner` 灌库时先 `DELETE FROM day04_vector_store` 再灌 3 份（要调真实 Embedding，约 1~2 秒），首个请求若撞上这段窗口就查不到数据。解法：等 `[prod] 灌库完成` 日志出现后再发请求，或空结果重试一次。这是启动竞态，不是检索逻辑错误。
6. **中文编译报 GBK 不可映射字符**：pom 已配 `project.build.sourceEncoding=UTF-8`。
7. **换模型后维度可能对不上**：`embedding.model` 换模型不用改 Java，但要确认新模型输出维度仍是 1024（表是 `vector(1024)`）；可用 `SELECT vector_dims(embedding) FROM day04_vector_store LIMIT 1;` 实测确认。

---

## 验收清单

- [x] 新增独立包 `com.ai.kb.rag.prod` 三个类，未改上午任何 mock 类
- [x] Bean 名全部 `prod` 前缀，与上午无冲突；`@Profile("prod")` 隔离
- [x] 用原生 `DashScopeEmbeddingModel`（非自写 HTTP 客户端），模型名走 `embedding.model` 配置
- [x] 查询走 `similaritySearch(float[], request)` + query textType 预编码
- [x] 启动日志出现 `Initializing PGVectorStore schema for table: day04_vector_store`
- [x] 三场景结果符合预期（无过滤泄露 / 单过滤仍泄露HR / 双过滤收敛）
- [x] 亲眼看到下推 SQL 谓词 `metadata::jsonb @@ '...'::jsonpath`
- [x] 业务表 `document_chunk` 未污染（126 条不变）
- [x] 能说清"为什么自建 JdbcTemplate""为什么 baseUrl 剥后缀""为什么 idType 改 TEXT""为什么过滤在距离计算前"
