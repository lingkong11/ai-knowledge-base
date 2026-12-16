# 真实向量模型 + pgvector 完整实现（独立模块 `com.ai.kb.rag.embed`）

> 目标：用 **Spring AI Alibaba 原生 API** 接真实向量模型（DashScope 兼容端点），配 pgvector 做向量存储与权限预过滤。
> **全配置化**（端点/Key/模型/维度/textType/表名/切块/检索/种子文档全部走 yml），默认启动即加载，开箱即用。
> 与工程内上午 mock 版、Day4 教学 prod 版、Day5 hybrid 版**四套完全隔离、互不影响**。

---

## 0. 这套和之前的有什么不一样

| 维度 | 上午 mock（`com.ai.kb.rag`） | Day4 prod（`rag.prod`） | 本模块（`rag.embed`） |
|---|---|---|---|
| 向量模型 | `MockEmbeddingModel`（64维哈希） | 原生 DashScope | **原生 DashScope** |
| 真实模型 | ❌ | ✅ | ✅ |
| 配置化 | 硬编码 | 半配置（模型名走配置，其余硬编码） | **全配置（零硬编码）** |
| 加载方式 | 默认 | 需 `@Profile("prod")` | **默认启动即加载** |
| 种子文档 | 写死在 Java | 写死在 Java | **写在 yml** |
| 灌库健壮性 | — | 失败拖垮启动 | **失败只告警、不拖垮启动** |
| URL 前缀 | `/rag` | `/rag-prod` | **`/embed`** |
| 数据表 | 内存 | `day04_vector_store` | **`rag_embed_vector`** |

一句话：**这是把 Day4 prod 版"生产化"后的干净版本**——同样的原生 API 和权限过滤，但配置完善、默认可用、和业务代码解耦。

---

## 1. 任务地图（先看清全貌再动手）

```
application.yml  (rag.embed.* 全配置 + seed-docs)
        │  @ConfigurationProperties 绑定
        ▼
EmbeddingProperties.java   ← 配置载体（Java 零硬编码）
        │
        ▼
EmbedConfig.java  (唯一装配中心)
        ├─ embedJdbcTemplate     自建 JdbcTemplate（主工程非 starter-jdbc）
        ├─ embedDocEmbeddingModel  原生 DashScopeEmbeddingModel  textType=document
        ├─ embedQueryEmbeddingModel mutate() 复制  textType=query
        ├─ embedVectorStore        PgVectorStore  表/维度/idType 全配置
        └─ embedSeedRunner         启动灌库（读 yml seed-docs，失败只告警）
        │
        ├─► EmbeddingIngestPipeline.java  切块 + 权限标签继承 + add 自动向量化
        │
        └─► EmbeddingQueryService.java    query 编码 + 权限过滤 + 下推检索 + 配置探针
                    │
                    ▼
              EmbedController.java  (/embed/* 四个端点)
```

六个文件，职责单一：**配置 → 装配 → 灌库 → 检索 → HTTP**。

---

## 2. 逐步实现

### Step 1：配置类 `EmbeddingProperties.java`

用 `@ConfigurationProperties(prefix = "rag.embed")` 把 yml 整段绑定成 Java 对象。这样 Java 里没有任何字面量常量，改配置不改代码。

```java
@ConfigurationProperties(prefix = "rag.embed")
public class EmbeddingProperties {
    private String apiUrl;          // MaaS 端点
    private String apiKey;          // 走环境变量
    private String model = "text-embedding-v3";
    private int dimensions = 1024;  // 须等于模型输出维度
    private boolean sendDimensions = false;
    private String docTextType = "document";
    private String queryTextType = "query";
    private String vectorTable = "rag_embed_vector";
    private String idType = "TEXT";
    // chunk/topK/threshold/seedOnStart ...
    private List<SeedDoc> seedDocs = new ArrayList<>();  // 种子文档也配置化
}
```

**为什么要配置化**：换模型、换端点、调切块大小、加文档，都是改 yml 或环境变量，无需重新写类——这是"各配置完善"的核心。

### Step 2：application.yml 配置段

```yaml
rag:
  embed:
    api-url: ${EMBEDDING_API_URL:}               # 可含 /compatible-mode/v1，代码自动剥
    api-key: ${EMBEDDING_API_KEY:}               # 环境变量注入，不写死
    model: ${EMBEDDING_MODEL:text-embedding-v3}
    dimensions: ${EMBEDDING_DIMENSIONS:1024}
    send-dimensions: ${EMBEDDING_SEND_DIMENSIONS:false}
    doc-text-type: ${EMBEDDING_DOC_TEXT_TYPE:document}
    query-text-type: ${EMBEDDING_QUERY_TEXT_TYPE:query}
    vector-table: ${EMBED_VECTOR_TABLE:rag_embed_vector}
    id-type: ${EMBED_ID_TYPE:TEXT}
    initialize-schema: ${EMBED_INIT_SCHEMA:true}
    chunk-size: ${EMBED_CHUNK_SIZE:100}
    chunk-overlap: ${EMBED_CHUNK_OVERLAP:20}
    min-chunk-chars: ${EMBED_MIN_CHUNK_CHARS:20}
    top-k: ${EMBED_TOP_K:5}
    similarity-threshold: ${EMBED_SIM_THRESHOLD:0.0}
    seed-on-start: ${EMBED_SEED_ON_START:true}
    seed-docs:                          # 种子文档直接写在配置里
      - id: doc-A
        tenant-id: t1
        doc-type: PUBLIC
        text: |
          差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元……
```

### Step 3：装配中心 `EmbedConfig.java`（原生 API 四段式）

```java
// ① 原生 DashScopeApi：框架负责签名/路径/序列化，不自写 HTTP
DashScopeApi api = DashScopeApi.builder()
        .baseUrl(baseUrl(p))     // 剥掉 /compatible-mode/v1 取实例根
        .apiKey(p.getApiKey())
        .build();

// ② 文档侧模型：textType=document（配置化）
DashScopeEmbeddingModel docEmbed = DashScopeEmbeddingModel.builder()
        .dashScopeApi(api)
        .defaultOptions(DashScopeEmbeddingOptions.builder()
                .model(p.getModel()).textType(p.getDocTextType()).build())
        .build();

// ③ 查询侧模型：mutate() 复制只改 textType，复用同一个 api
DashScopeEmbeddingModel queryEmbed = docEmbed.mutate()
        .defaultOptions(DashScopeEmbeddingOptions.builder()
                .model(p.getModel()).textType(p.getQueryTextType()).build())
        .build();

// ④ pgvector：表/主键类型/维度/建表全配置
PgVectorStore store = PgVectorStore.builder(jdbc, docEmbed)
        .vectorTableName(p.getVectorTable())
        .idType(PgVectorStore.PgIdType.valueOf(p.getIdType()))
        .dimensions(p.getDimensions())
        .initializeSchema(p.isInitializeSchema())
        .build();
```

**关键点**：
- `baseUrl()` 把 `.../compatible-mode/v1` 剥成实例根，原生模型自己拼 embedding 路径（MaaS 专属端点要求）。
- `mutate()` 是框架原生复制能力，避免重复构造 `DashScopeApi`。
- `idType=TEXT` 必须——默认 UUID，字符串 id（doc-A）会报 `Invalid UUID string`。
- 灌库 Runner 整段 try-catch：**Key 错/端点不通只告警、应用照常启动**，方便排查。

### Step 4：灌库管道 `EmbeddingIngestPipeline.java`

```
构造带权限标签的 Document → TokenTextSplitter 按配置切块（标签自动继承）→ store.add() 自动向量化
```
切块参数全部来自配置，`chunk-size / chunk-overlap / min-chunk-chars` 可调。

### Step 5：检索服务 `EmbeddingQueryService.java`

核心：query 用 **query textType** 预编码，走 `similaritySearch(float[], request)` 重载，与入库的 document 编码同空间；`Filter.Expression` 下推成 SQL WHERE。

```java
float[] qv = queryEmbed.embed(q);          // query 编码
SearchRequest req = SearchRequest.builder()
        .query(q).topK(props.getTopK())
        .similarityThreshold(props.getSimilarityThreshold())
        .filterExpression(b.and(b.eq("tenant_id", t), b.eq("doc_type", d)).build())
        .build();
store.similaritySearch(qv, req);           // 过滤在数据库层、距离计算前生效
```

### Step 6：Controller `EmbedController.java`

| 端点 | 作用 |
|---|---|
| `GET /embed/search?q=&tenantId=&docType=` | 权限预过滤检索（生产正确姿势） |
| `GET /embed/search-unsafe?q=` | 无过滤危险对照 |
| `GET /embed/filter-sql?tenantId=&docType=` | 打印下推 SQL 谓词，证明过滤在数据库层 |
| `GET /embed/config` | 配置探针，回显生效配置（Key 脱敏） |

---

## 3. 运行与验证

### 启动
```bash
cd E:/workspace/ai-knowledge-base
set -a && source .env && set +a        # 注入 EMBEDDING_API_URL/KEY/MODEL 与 PG 连接
export SERVER_PORT=18085
java -Dfile.encoding=UTF-8 -jar server/target/day01-demo-0.0.1-SNAPSHOT.jar
```
看到 `Initializing PGVectorStore schema for table: rag_embed_vector` 和 `[embed] 灌库完成` 即就绪。

### 实测结果（真实 DashScope 兼容端点 + 原生 pgvector）

**配置探针** `/embed/config`（Key 脱敏）：
```
api-url      : https://<host>/compatible-mode/v1
api-key      : sk-w***czvQ
model        : qwen3.7-text-embedding-flash
dimensions   : 1024
doc/query tt : document / query
vector-table : rag_embed_vector
id-type      : TEXT
```

**三场景**（query：一线城市住宿费能报多少）：

| 场景 | 返回 | 结论 |
|---|---|---|
| 无过滤 | doc-C(t2, **0.6452**)、doc-A(t1, 0.6248)、doc-B(HR, 0.3096) | **泄露跨租户 + HR 薪酬**，且 t2 数据分最高，最危险 |
| 只过滤 tenant=t1 | 仅 doc-A（HR 被挡） | 挡住跨租户与越权 |
| 双过滤 t1+PUBLIC | 仅 doc-A | ✅ 正确 |

**下推谓词**（真实打印）：
```
metadata::jsonb @@ '$."tenant_id" == "t1" && $."doc_type" == "PUBLIC"'::jsonpath
```

**健康确认**：
- 独立表 `rag_embed_vector` 自动建成，3 条数据，`vector_dims(embedding)=1024`
- 业务表 `document_chunk` 灌库前后均 **126 条，未污染**
- 应用日志 `ERROR/Exception` 计数 **0**
- 维度与模型输出匹配（原生 `DashScopeEmbeddingModel` 实测 1024 维）

---

## 4. 验收清单

- [x] 原生 `DashScopeEmbeddingModel` + `DashScopeApi`，无自写 HTTP 客户端
- [x] document / query 双 textType，mutate() 复制复用 api
- [x] 端点、Key、模型、维度、textType、表名、idType、切块、检索参数**全部配置化**
- [x] 种子文档写在 yml，非硬编码
- [x] 默认 profile 启动即加载，无需 `@Profile` 激活
- [x] 灌库失败只告警不拖垮启动
- [x] 权限过滤下推 SQL，距离计算前生效
- [x] 独立表，业务表零污染
- [x] 真机五端点验证通过，日志零异常
- [x] 与 mock / prod / hybrid 四套隔离，Bean 名全 embed 前缀 + @Qualifier

---

## 5. 排错复盘（本次真实踩坑）

1. **Bean 按类型歧义**：工程里 `RagConfig` 有 `MockEmbeddingModel` / `SimpleVectorStore`，hybrid 也有 `VectorStore`。解法：本模块所有 Bean 用 `embed` 前缀命名 + 所有注入点 `@Qualifier` 精确匹配，并直接用具体类型 `PgVectorStore`（非 `VectorStore` 接口）声明，彻底避开歧义。
2. **JdbcTemplate 缺失**：主工程用 `spring-boot-starter`（非 `starter-jdbc`），Boot 不自动装配 `JdbcTemplate`。解法：`EmbedConfig` 自建 `embedJdbcTemplate`。
3. **idType 默认 UUID**：字符串 id（doc-A）报 `Invalid UUID string`。解法：`id-type: TEXT`。
4. **baseUrl 带兼容路径**：直接把 `.../compatible-mode/v1` 给原生模型会拼错路径。解法：`baseUrl()` 正则剥后缀取实例根。
5. **维度不匹配**：MaaS 托管模型默认输出即 1024，与表 `vector(1024)` 一致；若换模型输出维度不同，必须同步改 `dimensions` 并重建表。
6. **灌库竞态**：`ApplicationRunner` 调真实 embedding 需 1~2 秒，看到 `Started` 后若首请求无命中，等 `[embed] 灌库完成` 日志再请求。

> 详细的源码链路与参数机理见同目录 `深度解读-真实向量模型与配置化.md`。
