# Day 4 · RAG 离线管道 + 权限预过滤（不可省）

> 学习路线：第 1 周 · 对接层 + Prompt + RAG 最小闭环 的第 4 天
> 任务原文：`F:/WorkBuddy/转型-Agent方向/AI 应用开发.md`
> - 上午：`RAG 离线管道：解析 → 语义分块 → Embedding → 写入 pgvector`（产出：知识库入库脚本）
> - 下午：`权限预过滤：先按 tenant_id/文档类型缩小范围，再做向量检索`（产出：带过滤的检索）**优先级 [必][不可省]**
> 前置：Day1 `LlmClient`、Day2 流式链路、Day3 RTFC Prompt（今天的 Context 就是检索出来的切片）
> 状态：**离线实测编译通过 + 全链路运行成功 + 三场景权限过滤验证**（2026-12-15，mock Embedding）

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| README.md（本文） | 一步步敲出 RAG 入库 + 权限预过滤，跑通三场景对比 | 动手主线 |
| [深度解读-RAG入库与权限预过滤.md](深度解读-RAG入库与权限预过滤.md) | TokenTextSplitter 滑动窗口 + EmbeddingModel + VectorStore.add + Filter 预过滤源码链 | 原理深挖 |

> **每日文档规范**：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

---

## 今天要拿到什么

1. **一条离线 RAG 入库管道**：把一份制度文档切成块 → 向量化 → 写进向量库。今天先用**内存版 `SimpleVectorStore` + mock Embedding** 跑通，不花钱、不依赖 Docker/Key——把"管道逻辑"练熟。
2. **权限预过滤的肌肉记忆**：检索前先按 `tenant_id` + `doc_type` 构造过滤条件，让人人只能搜到自己权限内的切片。**这是今天最不能省的一步**（路线原文标了 [不可省]）。
3. **亲眼看到三场景差异**：无过滤 → 泄露别人数据和敏感文档；只过滤租户 → 仍泄露敏感文档；双过滤 → 只剩权限内数据。这个对比就是面试能讲的故事。

> 为什么先用内存版而不是直接上 pgvector？因为本机 Docker 没启动、也没有 pgvector store 依赖。先用 `SimpleVectorStore` 把**过滤与检索的先后顺序**讲透（源码证明逻辑完全一致），生产版 pgvector 的写法放在"进阶"里，迁移时业务代码一行不改。

---

## 前置检查 / 目录结构

```bash
java -version                 # 应为 17
mvn -version                  # 应为 3.9.x
echo $JAVA_HOME               # D:/Install/JDK17
```

**代码落点**：为不污染主工程，今天的 RAG 代码放在**新建的 `rag` 包** `server/src/main/java/com/ai/kb/rag/`。最终要敲出的文件：

```
server/src/main/java/com/ai/kb/rag/
├── MockEmbeddingModel.java      # 离线确定性向量（今天跑通用）
├── RagIngestPipeline.java        # 解析→分块→入库 管道
└── RagQueryController.java       # 带权限预过滤的检索 HTTP 接口
```

**一个必须先配的坑**：`server/pom.xml` 的 `<properties>` 里要有 UTF-8 编码，否则中文源码编译报"GBK 的不可映射字符"：

```xml
<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
```

依赖方面，`spring-ai-commons`（含 `TokenTextSplitter`）、`spring-ai-vector-store`（含 `SimpleVectorStore`/`FilterExpressionBuilder`）由现有 BOM 管理，加到 `dependencies` 即可（**具体版本不用写，BOM 会管**）：

```xml
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-commons</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-vector-store</artifactId>
</dependency>
```

> 安全提醒：`.envlearn` 里有真实 `LLM_API_KEY`，已被 `.gitignore` 的 `.env*` 忽略，不会入库。**今天全程用 mock，不碰真实 Key**；进阶里用 Key 也走环境变量，绝不写进 Java 文件。

---

## Step 1 · 认识今天的主角：三个类，各管一段

先建立心智模型，别急着敲。整条管道就是三个类接力：

| 类 | 来自 jar | 管什么 | 一句话 |
|---|---|---|---|
| `TokenTextSplitter` | spring-ai-commons | 分块 | 把长文档切成带重叠的小块，按标点断句 |
| `EmbeddingModel` | spring-ai-model | 向量化 | 文本 → 高维向量（今天 mock，生产 DashScope） |
| `SimpleVectorStore` | spring-ai-vector-store | 入库+检索 | 存向量和 metadata，检索时按条件过滤 |

源码核验（都在本地 sources.jar，可复查）：
- `TokenTextSplitter` 构造器校验 `chunkOverlap < chunkSize`（`TokenTextSplitter.java:131-133`）
- `EmbeddingModel.embed(String)` 便捷方法（`EmbeddingModel.java:49-53`）
- `SimpleVectorStore.add()` 内部自动向量化（`SimpleVectorStore.java:115-127`）

详见深度解读 §1~§3。

---

## Step 2 · 写离线 mock Embedding `MockEmbeddingModel.java`

在 `com.ai.kb.rag` 包下新建。它把文本切成字符二元组（bigram），哈希到 64 维向量并归一化——**相同/相似文本得到相近向量**，让检索可复现，且不花一分钱。

```java
package com.ai.kb.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 确定性 mock Embedding：字符 bigram 哈希到 64 维并 L2 归一化。
 * 仅供本地跑通管道；生产替换成 DashScopeEmbeddingModel（见进阶）。
 */
public class MockEmbeddingModel extends AbstractEmbeddingModel {

    private static final int DIM = 64;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> out = new ArrayList<>();
        List<String> texts = request.getInstructions();
        for (int i = 0; i < texts.size(); i++) {
            out.add(new Embedding(embed(texts.get(i)), i));
        }
        return new EmbeddingResponse(out);
    }

    @Override
    public float[] embed(Document document) {
        return embed(document.getText());
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[DIM];
        String s = text.replaceAll("\\s+", "");
        for (int i = 0; i < s.length() - 1; i++) {
            v[Math.abs(s.substring(i, i + 2).hashCode()) % DIM] += 1.0f;
        }
        if (s.length() == 1) v[Math.abs(s.hashCode()) % DIM] += 1.0f;
        float norm = 0;
        for (float x : v) norm += x * x;
        norm = (float) Math.sqrt(norm);
        if (norm > 0) for (int i = 0; i < DIM; i++) v[i] /= norm;
        return v;
    }

    @Override
    public int dimensions() {
        return DIM;
    }
}
```

**一句话原理**：`EmbeddingModel` 接口真正要实现的核心是 `call(EmbeddingRequest)` 和 `embed(Document)`（`EmbeddingModel.java:39,42`）；其余 `embed(String)`、`dimensions()` 都是 default 便捷方法。所以 mock 一个 embedding 很便宜——这正是离线实测能成立的原因。

---

## Step 3 · 写入管道 `RagIngestPipeline.java`

三步：**构造带权限标签的 Document → 分块 → 入库**。关键是第一步就把 `tenant_id`/`doc_type` 放进 metadata——分块器会把它们自动遗传给每个切片（`TextSplitter.java:104-113`）。

```java
package com.ai.kb.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;

import java.util.*;

/** RAG 入库管道：解析(构造Document) → 语义分块 → 写入向量库 */
public class RagIngestPipeline {

    private final SimpleVectorStore store;
    private final TokenTextSplitter splitter;

    public RagIngestPipeline(SimpleVectorStore store) {
        this.store = store;
        // chunkSize 按 token 计；中文一字≈1~2 token，所以给到 100
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(100)
                .withChunkOverlap(20)
                .withMinChunkSizeChars(20)
                .build();
    }

    /** 把一份带元数据的原始文本切块并入库 */
    public int ingest(String id, String text, String tenantId, String docType) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("tenant_id", tenantId);
        meta.put("doc_type", docType);
        meta.put("doc_id", id);
        Document doc = new Document(id, text, meta);   // 权限标签进原始 Document

        List<Document> chunks = splitter.split(List.of(doc));  // 切块，标签自动继承
        store.add(chunks);                              // add 内部自动向量化（SimpleVectorStore.java:125）
        return chunks.size();
    }
}
```

**两个关键点**（实测踩坑换来的）：
1. **不要手动 embed**。`store.add(chunks)` 内部会逐个调 `embeddingModel.embed(document)`（`SimpleVectorStore.java:125`），你再手动向量化是多余的。
2. **中文 chunkSize 要给够**。`chunkSize=20` 时中文只装十来个字，切成一堆碎块；调到 100 才是一段完整制度。token ≠ 字符，这是新手第一坑。

---

## Step 4 · 带权限预过滤的检索 `RagQueryController.java`

这是**今天最重要的文件**。三步：拼过滤条件 → 放进 `SearchRequest` → 检索。做成 HTTP 接口，一次请求跑三个场景对比，亲眼看到过滤效果。

```java
package com.ai.kb.rag;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/rag")
public class RagQueryController {

    private final SimpleVectorStore store;

    // 用构造器注入 store（见 Step 5 的 Bean 配置）
    public RagQueryController(SimpleVectorStore store) {
        this.store = store;
    }

    @GetMapping("/search")
    public String search(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q,
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "PUBLIC") String docType) {

        StringBuilder sb = new StringBuilder();
        FilterExpressionBuilder b = new FilterExpressionBuilder();

        // ★ 权限预过滤：租户 + 文档类型双维度，先于向量检索生效
        Filter.Expression filter = b.and(
                b.eq("tenant_id", tenantId),
                b.eq("doc_type", docType)).build();

        SearchRequest request = SearchRequest.builder()
                .query(q)
                .topK(5)
                .filterExpression(filter)   // 关键：把过滤条件挂进检索请求
                .build();

        List<Document> hits = store.similaritySearch(request);
        sb.append("查询：").append(q)
          .append(" | 权限范围：tenant=").append(tenantId)
          .append(", type=").append(docType).append("\n");
        for (Document d : hits) {
            sb.append(String.format("  %s score=%.4f doc_id=%s :: %s%n",
                    d.getId(), d.getScore(), d.getMetadata().get("doc_id"),
                    d.getText().replace("\n", " ")));
        }
        return sb.toString();
    }

    /** 危险对照：故意不加过滤，用来演示越权泄露 */
    @GetMapping("/search-unsafe")
    public String searchUnsafe(@RequestParam(defaultValue = "一线城市住宿费能报多少？") String q) {
        List<Document> hits = store.similaritySearch(
                SearchRequest.builder().query(q).topK(5).build());  // 无 filter = 全放行
        StringBuilder sb = new StringBuilder("【无过滤·危险】所有租户/所有类型都会返回：\n");
        for (Document d : hits) {
            sb.append(String.format("  tenant=%s type=%s :: %s%n",
                    d.getMetadata().get("tenant_id"), d.getMetadata().get("doc_type"),
                    d.getText().replace("\n", " ")));
        }
        return sb.toString();
    }
}
```

**一句话原理**：`SimpleVectorStore.doSimilaritySearch()` 源码里 `.filter(...)`（`:154`）在 `.map(算cosine)`（`:155`）**之前**——被过滤掉的文档根本不参与相似度计算，保证 topK 全在权限内。这就是"预过滤"而非"检索后再筛"的关键。详见深度解读 §4。

> ⚠️ 坑：`and(...)` 的参数必须是 `b.eq(...)` 返回的 `Op`，**不是** `build()` 后的 `Expression`。要最后统一 `.build()`。写错编译期就报错。

---

## Step 5 · 装配 Bean 并灌入演示数据

新建配置类（或在启动类里加 `@Bean`），把所有东西串起来，启动时灌入三份文档演示跨租户+敏感级别：

```java
package com.ai.kb.rag;

import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagConfig {
    @Bean
    public MockEmbeddingModel mockEmbeddingModel() { return new MockEmbeddingModel(); }

    @Bean
    public SimpleVectorStore simpleVectorStore(MockEmbeddingModel embedding) {
        SimpleVectorStore store = SimpleVectorStore.builder(embedding).build();
        RagIngestPipeline pipe = new RagIngestPipeline(store);
        // 文档A：t1 公开差旅制度；文档B：t1 仅HR薪酬制度；文档C：t2 公开差旅制度
        pipe.ingest("doc-A", """
                差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元，其他城市 300 元。
                交通费实报实销。报销申请需在出差结束后 30 天内提交。发票必须是增值税专用发票。
                """, "t1", "PUBLIC");
        pipe.ingest("doc-B", """
                薪酬保密制度（仅限 HR）。员工薪酬信息属于公司机密，任何员工不得打听或传播他人薪资。
                违反者视情节给予警告直至解除劳动合同。薪资调整由 HR 统一通知本人。
                """, "t1", "HR_ONLY");
        pipe.ingest("doc-C", """
                差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元，其他城市 300 元。
                交通费实报实销。报销申请需在出差结束后 30 天内提交。发票必须是增值税专用发票。
                """, "t2", "PUBLIC");
        return store;
    }
}
```

---

## Step 6 · 运行，亲眼验证三场景差异

IDE 启动 `KnowledgeBaseApplication`，然后依次请求（输出在 HTTP 响应体）：

```bash
# 场景1：无过滤 —— 看越权泄露
curl -s "http://localhost:8080/rag/search-unsafe"

# 场景2：只过滤 t1/PUBLIC —— 权限内正确结果
curl -s "http://localhost:8080/rag/search?q=一线城市住宿费能报多少&tenantId=t1&docType=PUBLIC"

# 场景3：换成 HR_ONLY 类型 —— 只有 HR 文档
curl -s "http://localhost:8080/rag/search?q=薪酬&tenantId=t1&docType=HR_ONLY"
```

**本机实测输出（mock Embedding，`chunkSize=100`）**：

```
场景1 无过滤（危险对照）：
  tenant=t1 type=HR_ONLY :: 薪酬保密制度（仅限 HR）…  score=0.5136   ← 敏感薪酬泄露！
  tenant=t1 type=PUBLIC  :: 差旅报销制度（内部公开）…  score=0.2843
  tenant=t2 type=PUBLIC  :: 差旅报销制度（内部公开）…  score=0.2843   ← 别的租户泄露！

场景2 tenant=t1 AND doc_type=PUBLIC：
  tenant=t1 type=PUBLIC  :: 差旅报销制度（内部公开）…  score=0.2843   ← 只剩权限内数据 ✓

场景3 tenant=t1 AND doc_type=HR_ONLY（q=薪酬）：
  tenant=t1 type=HR_ONLY :: 薪酬保密制度（仅限 HR）…                    ← 类型过滤生效 ✓
```

**关键观察**：
- 无过滤时，一条 HR 薪酬制度（score 最高！）和一条 t2 租户数据都混进了结果——**相似度最高的恰恰是不该看的敏感文档**，这就是"答对是运气、泄露是必然"的直观证据。
- 加了双维度过滤后，结果收敛到权限内，跨租户和敏感类型都被挡住。
- 过滤发生在相似度计算之前（`SimpleVectorStore.java:154`），所以 topK 不会被"过滤后不够 5 条"的问题困扰。

---

## 核心结论（面试能讲的）

1. **RAG 入库管道 = 解析 → 分块 → Embedding → 入库**。`TokenTextSplitter` 用滑动窗口（步长 = chunkSize - overlap）+ 标点边界优化切块；`VectorStore.add()` 内部自动向量化并连同 metadata 一起存。
2. **切块自动继承 metadata**（`TextSplitter.java:104-113`）——所以权限标签要在构造原始 Document 时就放进去，这是预过滤能成立的前提。
3. **权限预过滤必须双维度**（`tenant_id` + `doc_type`），且必须**先于向量检索**。源码 `.filter()` 在算 cosine 之前，保证 topK 全在权限内；只过滤租户会漏掉敏感类型文档。
4. **不传 filter = 全部放行**（`SimpleVectorStore.java:165`）——静默越权不报错，必须靠代码审查和测试兜底。
5. **生产迁移**：本地 `SimpleVectorStore` → 生产 `PgVectorStore`，业务逻辑一行不改；靠 B-tree 索引做预过滤 + HNSW 索引做向量检索，分工明确。

---

## 验收清单

- [x] 能说清 RAG 入库管道四步各自的作用
- [x] 理解 `chunkSize` 是 token 单位、中文要放大，`chunkOverlap` 是相邻块重叠
- [x] 知道权限标签要放进原始 Document metadata，切块时会继承
- [x] 亲眼看到三场景差异（无过滤泄露 / 双过滤收敛）
- [x] 能说出"预过滤先于相似度计算"的源码依据（filter 在 map 之前）
- [ ] （进阶）把 mock 换成 `DashScopeEmbeddingModel`，用真实 Key 跑一遍
- [ ] （进阶）把 `SimpleVectorStore` 换成 `PgVectorStore`，连本机 Postgres 写入 `document_chunk`

---

## 进阶任务（接真实模型 / pgvector）

**进阶1 · 换真实 Embedding**（有 Key 时）。把 `MockEmbeddingModel` Bean 换成：

```java
@Bean
public DashScopeEmbeddingModel embeddingModel(@Value("${llm.api.key:}") String key) {
    return new DashScopeEmbeddingModel(
            DashScopeApi.builder().apiKey(key).build(),
            MetadataMode.NONE,   // 只嵌正文，不让 metadata 污染向量
            DashScopeEmbeddingOptions.builder()
                    .model("text-embedding-v3").build(),
            RetryUtils.DEFAULT_RETRY_TEMPLATE);
}
```

注意 `textType`：文档入库用 `DOCUMENT`、查询用 `QUERY`（text-embedding-v3 支持），混用是"检索不准"的常见根因。详见深度解读 §2.2。

**进阶2 · 换 pgvector**。本地 Docker 未启动、且缺 `spring-ai-pgvector-store` 依赖，需先 `docker compose up -d postgres` 并加依赖。表结构项目里已备好（`docs/docker/init.sql` 的 `document_chunk`，含 `vector(1024)` 和两个索引）。迁移时 `RagIngestPipeline`/`RagQueryController` 的业务代码不用改，只换 `VectorStore` 实现 Bean。

---

## 排错复盘（实测踩坑）

1. **中文源码编译报"GBK 的不可映射字符"**：Maven 默认按平台 GBK 编译。解法：`pom.xml` 加 `<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>`。
2. **`chunkSize=20` 把中文切成 54 个碎块（每块几个字）**：token ≠ 字符，中文一字≈1~2 token。解法：中文起步 chunkSize=100~200，实测看切片内容再调。
3. **想当然手动 embed 再 set**：`SimpleVectorStore.doAdd():125` 已自动向量化。解法：直接 `store.add(chunks)`。
4. **`Op.build()` 与 `and(Op,Op)` 参数类型不匹配**：`and` 要 `Op` 不要 `Expression`。解法：`and(b.eq(...), b.eq(...)).build()`，最后统一 build。
5. **bash 控制台中文乱码**：`java -Dfile.encoding=UTF-8` 已设，是终端按 GBK 解码的显示问题。解法：输出重定向到文件用 UTF-8 工具看；不影响程序逻辑。
6. **curl 直接发中文参数返回 400 Bad Request**：curl 未对中文 URL 编码，Spring/Tomcat 拒收。解法：`curl --get --data-urlencode "q=一线城市住宿费能报多少"` 让 curl 自动编码。注意 400（端点存在但参数错）与 404（端点不存在）的区别——400 反而证明接口已加载。

---

## 实际实现与代码检查报告（2026-12-15）

用户亲手敲完后，按 skill 步骤 6 做完整检查，结论如下。

**代码落点对照表**：

| 文件 | 状态 | 说明 |
|---|---|---|
| `server/src/main/java/com/ai/kb/rag/MockEmbeddingModel.java` | ✅ 已实现 | 与实测参考完全一致（bigram 哈希 + L2 归一化） |
| `server/src/main/java/com/ai/kb/rag/RagIngestPipeline.java` | ✅ 已实现 | 权限标签进原始 Document，切块自动继承 |
| `server/src/main/java/com/ai/kb/rag/RagQueryController.java` | ✅ 已实现 | `/rag/search`（双过滤）+ `/rag/search-unsafe`（危险对照） |
| `server/src/main/java/com/ai/kb/config/RagConfig.java` | ✅ 已实现 | **一处合理改进**：放在 `config` 包（与 CorsConfig 并列），比文档建议的 `rag` 包更规范；装配 3 份演示文档 |
| `server/pom.xml` | ✅ 已改 | 加 UTF-8 编码 + spring-ai-commons/vector-store 两个依赖 |

**检查结论**：

1. **编译**：`mvn compile` 通过（EXIT 0），无错误。
2. **运行**：应用在 8080 已加载 Day4 代码，`/rag/*` 三个端点实测通过。
3. **三场景实测**（`curl --get --data-urlencode` 正确编码中文）：

```
场景1 无过滤（危险对照）：
  tenant=t1 type=HR_ONLY :: 薪酬保密制度…   ← 敏感薪酬泄露
  tenant=t2 type=PUBLIC  :: 差旅报销制度…   ← 跨租户泄露
  tenant=t1 type=PUBLIC  :: 差旅报销制度…

场景2 tenant=t1 AND doc_type=PUBLIC：
  5f6a557d… doc_id=doc-A :: 差旅报销制度…   ← 只剩权限内数据 ✓

场景3 tenant=t1 AND doc_type=HR_ONLY（q=薪酬）：
  288c0a61… doc_id=doc-B :: 薪酬保密制度…   ← 类型过滤生效 ✓
```

4. **核心现象确认**：无过滤时跨租户 + 敏感数据全泄露；双过滤后结果收敛到权限内——权限预过滤的必要性被亲眼验证。

**一个理解要点**：curl 直接带中文 query 会返回 400（不是 404），因为中文未做 URL 编码。用 `curl --get --data-urlencode` 才对；400 反而证明端点已加载（404 才是没加载）。这个坑已补进排错复盘第 6 条。
