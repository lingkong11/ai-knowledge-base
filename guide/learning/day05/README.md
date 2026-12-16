# Day 5 · 混合检索（BM25 + 向量 + RRF）+ 评估基线

> 学习路线：第 1 周 · 对接层 + Prompt + RAG 最小闭环 的第 5 天
> 任务原文：`F:/WorkBuddy/转型-Agent方向/AI 应用开发.md`
> - 上午：`混合检索：BM25 + 向量 + RRF 融合`（产出：混合检索链路）**优先级 [必]**
> - 下午：`建 20 条 Golden Set，跑 Hit Rate 基线，记录失败样本`（产出：评估基线）**优先级 [必]**
> - 可选：`Rerank 对比实验`（[可砍]，路线明确第一个可砍的就是它）
> 前置：Day4 RAG 入库 + 权限预过滤（今天检索出来的结果就是喂给 Prompt 的 Context）
> 状态：**离线实测编译通过 + 主工程启动 + 五个端点真机验证**（2026-12-16，mock Embedding，不依赖 Key/网络）

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| README.md（本文） | 一步步敲出 BM25 检索 + RRF 融合 + Golden Set 评估，跑通三路对比 | 动手主线 |
| [深度解读-混合检索与RRF融合.md](深度解读-混合检索与RRF融合.md) | BM25 公式与 k1/b 机理 + RRF 倒数排名原理 + Spring AI 融合器源码对比 + Hit Rate/MRR | 原理深挖 |

> **每日文档规范**：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

---

## 今天要拿到什么

1. **两条互补的召回通路**：BM25（稀疏/关键词，靠词面精确匹配）+ 向量（稠密/语义，靠 embedding 相似度）。它俩各有盲区——这正是要"混合"的原因。
2. **一个 RRF 融合器**：把两路的**排名**（不是分数！）合成一个列表。为什么不用分数？因为 BM25 分数能到 9.97、余弦只有 0.44，量纲根本不同，直接比大小没有意义。
3. **一条评估基线**：20 条标注好的「问题→应命中文档」，算出 Hit Rate@1/3/5 和 MRR。没有这条基线，调检索就是盲调——这是路线把评估列为 [必] 的原因。

> 今天所有代码在**独立包 `com.ai.kb.rag.hybrid`**，与 Day4 上午 `rag`、下午 `rag.prod` 完全隔离。向量侧用 mock embedding 只验证"融合机制"，**不调用任何 LLM**（应用能启动是因为其他 Day 的 Bean 需要 key，算法本身离线）。

---

## 前置检查 / 目录结构

```bash
java -version        # JDK17
cd E:/workspace/ai-knowledge-base/server
mvn -o compile -Dmaven.repo.local=E:/repo   # 应 BUILD SUCCESS
```

本次依赖**无需新增**：`spring-ai-commons`（Document）+ `spring-ai-vector-store`（SimpleVectorStore/Cosine）Day4 已在 pom。BM25 与 RRF 是自己写的纯 Java 类，零新依赖。

要敲出的文件树：

```
server/src/main/java/com/ai/kb/rag/hybrid/
├── ChineseTokenizer.java        # ① 中文 bigram 分词
├── Bm25Retriever.java            # ② BM25 稀疏检索
├── RrfFusion.java                # ③ RRF 倒数排名融合
├── GoldenSetEvaluator.java       # ④ 评估器 + 20 条标注集
├── HybridRagConfig.java          # ⑤ Bean 装配（全加 hybrid 前缀）
└── HybridRagController.java      # ⑥ 对外接口 /rag-hybrid/*
```

---

## Step 1 · 中文分词：字符 bigram

中文没有空格，分词是 BM25 的第一步。用一个零依赖的取巧办法：**相邻两字组成一个 token**（bigram），英文/数字整段保留。

> 为什么不引入 IK/jieba？教学阶段变量越少越好——BM25 和向量侧共用同一套 token，才能干净地对比"两种召回的差异"。生产换专业分词器时，算法层一行不动。

代码见 `ChineseTokenizer.java`。核心：

```java
public static List<String> tokenize(String text) {
    String s = text.toLowerCase().replaceAll("\\s+", "");
    List<String> tokens = new ArrayList<>();
    for (int i = 0; i < s.length(); ) {
        char c = s.charAt(i);
        if (c < 128 && Character.isLetterOrDigit(c)) {   // 英文/数字整段
            ...  // "vip3" 作为一个 token
        } else {
            if (i < s.length() - 1) tokens.add(s.substring(i, i + 2)); // 中文 bigram
            i++;
        }
    }
    return tokens;
}
```

**验证**（接口 `/rag-hybrid/tokenize?q=一线城市住宿费能报多少`）：

```
tokens: [一线, 线城, 城市, 市住, 住宿, 宿费, 费能, 能报, 报多, 多少]
```

---

## Step 2 · BM25 检索器（自己实现）

Spring AI 2.1 **没有内置 BM25**（已核验 `spring-ai-rag` jar 类清单），自己实现。BM25 = TF-IDF + 词频饱和 + 长度归一化：

```
score(Q,D) = Σ IDF(t) · tf(t,D)·(k1+1) / [ tf(t,D) + k1·(1 - b + b·|D|/avgdl) ]
```

两个关键参数（详见深度解读）：
- **k1=1.5**：词频饱和点，抑制"某词重复 100 次"的刷分。
- **b=0.75**：文档长度惩罚，防止长文档仅因词多就占便宜。

代码见 `Bm25Retriever.java`。构造时预计算 `df`（含该词的文档数）和 `avgdl`（平均长度），检索时对每篇文档累加每个 query token 的贡献。

**实测**：查询"一线城市出差住宿费能报多少？"，BM25 把正确答案 d01 排第一（score **9.9703**），d07（t2 差旅）第二（4.8928）——关键词召回非常准。

---

## Step 3 · 向量侧 + RRF 融合

向量侧直接用 Day4 的 `MockEmbeddingModel` + `SimpleVectorStore`（源码 `SimpleVectorStore.java:150-160`：embed query → filter → cosine → 排序 → topK，`:270` 是余弦实现）。

**RRF 融合**（自己实现，公式 `RRF(d) = Σ 1/(k + rank)`）的动机必须先讲清。看 Spring AI 自带的融合器源码 `ConcatenationDocumentJoiner.java:54-63`：

```java
// 框架自带的 joiner：拼起来 → 按 id 去重(保留首次) → 直接按 score 排序
.collect(Collectors.toMap(Document::getId, Function.identity(), (existing, duplicate) -> existing))
.values().stream()
.sorted(Comparator.comparingDouble((Document doc) -> doc.getScore() != null ? doc.getScore() : 0.0).reversed())
```

它**直接拿分数排序**——但 BM25 分数是 9.97、余弦是 0.44，量纲完全不同。RRF 的天才之处在于**只用排名不用分数**，`1/(60+rank)` 把不同来源的分数统一成可加的"排名贡献"。代码见 `RrfFusion.java`。

> k 的作用：k 越大越"民主"（头名优势被抹平），越小越"只信第一名"，文献经验值 60。今天实测发现小数据集上 k 不敏感（见 Step 5）。

---

## Step 4 · Golden Set 与评估指标

20 条标注样本写在 `GoldenSetEvaluator.goldenSet()`，每条是 `问题 → 应命中的 doc_id`。评估两个指标：

- **Hit Rate@K**：topK 里有没有命中正确答案（二值）。关注"找不找得到"。
- **MRR**：正确答案排第几，`1/rank` 的平均。关注"排得靠不靠前"。

另外加一组 **8 条挑战集**（口语化改写，词面与文档不重合），专门暴露 BM25 的词面失配——这是让对比有说服力的关键。

---

## Step 5 · 真机验证结果

启动（需加载 `.env` 让应用其它 Bean 能初始化，但 Day5 算法不调用 LLM）：

```bash
cd E:/workspace/ai-knowledge-base && set -a && source .env && set +a
export SERVER_PORT=18084
java -Dfile.encoding=UTF-8 -jar server/target/day01-demo-0.0.1-SNAPSHOT.jar
```

**主集（20 条·书面表达）**：

| 方法 | Hit@1 | Hit@3 | Hit@5 | MRR@10 |
|---|---|---|---|---|
| BM25 | **1.000** | **1.000** | **1.000** | **1.000** |
| 向量 | 0.550 | 0.850 | 1.000 | 0.710 |
| RRF 融合 | 0.750 | 1.000 | 1.000 | 0.975 |

**挑战集（8 条·口语改写，制造词面失配）**：

| 方法 | Hit@1 | Hit@3 | Hit@5 | MRR@10 |
|---|---|---|---|---|
| BM25 | **0.375** | **0.625** | 0.625 | 0.479 |
| 向量 | 0.125 | 0.375 | 0.500 | 0.303 |
| RRF 融合 | 0.250 | 0.500 | **0.875** | **0.616** |

**k 参数敏感性（挑战集）**：k=1/10/60/100 的 Hit@3 全是 0.500、Hit@5 全是 0.875——**小数据集上 k 不敏感**，这是诚实结论（语料只有 10 篇，排名分布稀疏，k 的变化被淹没）。

### 两个最值得记住的现象（面试故事）

1. **"BM25 满分"不代表混合检索没用**。主集 query 都是照着文档词面写的，BM25 当然准；但挑战集一改口语（"住一晚酒店钱最多给报多少" vs 文档"住宿费每晚上限500元"），BM25 Hit@1 从 1.0 掉到 0.375。**词面失配是关键词检索的死穴**。
2. **RRF 的价值是"补召回"，不是"提精度"**。挑战集 Hit@5 上 RRF(0.875) 反超 BM25(0.625)——因为两路各有盲区，融合后"至少一路捞到"的概率更高。但主集里 BM25 明明第一，RRF 反而拉低了 Hit@1（0.75），因为向量侧那一路有噪音（见单查询结果：无关的 d10 被 mock 向量排第一）。**这告诉我们：一路强一路弱时，混合未必赢；两路互补时，混合才赢。**

---

## 核心结论（面试能讲的）

1. **稀疏（BM25）与稠密（向量）是互补的**：前者抓词面精确匹配，后者抓语义相似；单一路都有盲区。
2. **融合不能用分数，要用排名**：不同召回方法的分数不可比，RRF 用 `1/(k+rank)` 把它们变成可加的排名贡献。Spring AI 自带的 `ConcatenationDocumentJoiner` 直接按 score 排序，没有解决量纲问题。
3. **评估先于优化**：20 条 Golden Set + Hit Rate/MRR 是基线；没有基线，"调得好"是无法证明的。挑战集专门测词面失配，比主集更能区分方法优劣。
4. **RRF 提升召回鲁棒性，不保证精度**：互补时赢、一路是噪音时可能输——这是诚实的工程判断，不是"混合一定更好"。
5. **一切皆可在无 Key、无 Docker 下验证**：用 mock embedding 验证融合机制的正确性，换真实模型时算法层不动。

---

## 验收清单

- [x] 中文 bigram 分词器，输出可解释（Step 1）
- [x] BM25 检索器自己实现，k1/b 参数机理清楚（Step 2）
- [x] RRF 融合器只用排名，规避分数不可比（Step 3）
- [x] 20 条 Golden Set + 挑战集，Hit Rate@K / MRR 可算（Step 4）
- [x] 五个 HTTP 端点真机验证通过（Step 5）
- [x] 独立包 + Bean 前缀隔离，与 rag / rag.prod 零冲突（启动日志无 Bean 歧义）
- [x] 深度解读含真实源码 file:line 证据

---

## 进阶任务（可选，路线标记 [可砍] 的 Rerank）

- **接真实向量模型**：把 `HybridRagConfig.hybridVectorStore()` 里的 `MockEmbeddingModel` 换成 Day4 下午的 `DashScopeEmbeddingModel` + `PgVectorStore`，BM25/RRF/评估器一行不改——验证"算法层与模型层解耦"。换模型后重点重跑挑战集，看语义召回是否补上 BM25 的词面盲区。
- **Rerank 对比（可砍）**：在 RRF 融合后再接一个 Cross-Encoder 重排 top10，比较 Hit@1 是否提升。路线明确这是第一个可砍项，时间不够直接跳过。
- **权限预过滤叠加**：Day5 的检索结果也应遵守 `tenant_id`/`doc_type` 过滤——把 Day4 的 `Filter.Expression` 加到 BM25 候选集构造和向量 `SearchRequest` 上（框架侧 `SimpleVectorStore.java:154` 已证明 filter 在 cosine 之前）。

## 排错复盘

| 现象 | 根因 | 修复 / 通用思路 |
|---|---|---|
| 启动报 `provider=dashscope 时必须配置 dashscope.api-key` | 应用其它 Day 的 `llmClient` Bean 需要 key；与 Day5 算法无关 | 启动时 `source .env` 注入即可；Day5 本身不调用 LLM |
| `expected single matching bean but found 2`（MockEmbeddingModel） | hybrid 若把 `MockEmbeddingModel` 注册成 Bean，会与上午 `RagConfig` 的同类型 Bean 冲突 | hybrid  embedding 在方法内 `new`，不注册 Bean——做到与上午零耦合 |
| BM25 分数在单查询接口显示 `-1` | BM25 的分数是算法自带的，没写回 `Document.getScore()`（那是 null） | 单查询接口直接用 `Bm25Retriever.Hit.score()` 显示，不依赖 Document |
| `/tokenize?q=中文` 返回 400 | 中文没做 URL 编码，Tomcat 按 RFC 7230 拒绝原始非 ASCII 字符 | 用 `curl --get --data-urlencode` 或浏览器自动编码 |
| `Hit` 变量名与 lambda 参数 `h` 冲突编译失败 | Java 局部变量与 lambda 参数同名 | 改名（如 lambda 用 `rr`）|
