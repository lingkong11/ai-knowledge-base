# KB-AI-003 Proposal — 混合检索与评估基线

- Change: KB-AI-003
- 类型: Build-Feature（L2）
- 分支: feat/KB-AI-003（基于 dev @ ce7b62d，含 KB-FIX-001）
- 覆盖: 开发计划 Day5
- 状态: G1 待用户确认（用户「开工，先做 KB-AI-003」≈ A 级接受）

## 背景

KB-AI-002 已交付向量检索与权限预过滤，但单一向量召回对关键词精确匹配（如制度编号、专有名词）偏弱，且没有量化基线，无法判断"优化"是否有效。本 change 补两路召回融合与可复跑评估。

## 范围

1. 混合检索：BM25 路（`tsvector` 全文检索，SQL 下推权限过滤）+ 向量路（复用 KB-AI-002 的 `PgVectorSqlBuilder`）→ `RrfFusion` 按名次融合。
2. 评估基线：20 条 Golden Set（question + relevantDocIds）+ `HitRateCalculator` + 失败样本分类 + 可复跑报告。
3. Rerank 对比：按 D4 默认"可砍"，不做，不进关键路径。

## 非目标

- 不改入库管道与权限预过滤语义（KB-AI-002 已冻结）。
- 不改 Agent / Prompt / SSE / 前端（KB-AI-004 起）。
- 不接真实 pgvector 端到端（本机 Docker daemon 未运行，沿用 KB-AI-002 约束）。
- 不接生产、不 push、不打 tag。

## SHALL 行为与验收

- **SHALL-1** 给定关键词查询，当构造 BM25 SQL，则 `websearch_to_tsquery` 与 `ts_rank` 出现在 SQL 中，且 FilterSpec 三条件按下推契约进入 WHERE。
  验收：`Bm25SqlBuilderTest` 断言 SQL 文本与参数顺序。
- **SHALL-2** 给定两路召回（各带重复 chunkId 与不同分数尺度），当执行 RRF 融合，则结果按 `1/(k+rank)` 求和降序、chunkId 去重，且不依赖原始分数绝对值。
  验收：`RrfFusionTest` 用两路 rank 相反的数据断言融合顺序与去重。
- **SHALL-3** 给定 N 条 Golden Case 与 topK 召回，当计算 Hit Rate，则 = topK 内命中至少一个 relevantDocId 的案例数 / N。
  验收：`HitRateCalculatorTest` 断言命中/未命中/空召回三类边界。
- **SHALL-4** 给定失败案例，当归类，则分为 `NO_RECALL`（两路均无候选）、`FILTERED`（有候选但被权限过滤剔除）、`RANKED_OUT`（有候选但在 topK 外）之一。
  验收：`FailureClassifierTest` 断言三类各命中一例。
- **SHALL-5** 给定同一 Golden Set 与同一召回器，当重复评估，则 Hit Rate 与报告内容一致。
  验收：`EvaluateUseCaseTest` 跑两次断言报告相等。

## 决策依据

- D4 Rerank：用户此前"3 默认"沿用方案 §12 建议——可砍，先保 Hit Rate 基线。
- 无真实 pgvector 时，SQL 下推与融合正确性用文本/参数断言 + 纯领域服务测试证明。
- `tsvector` 用 `simple` 配置 + `websearch_to_tsquery`，中文按空格/标点切词；不引入中文分词插件（pg_jieba/zhparser），避免扩大环境依赖。

## 风险与止损

- 中文 `simple` 配置对整句无空格文本召回有限：Golden Set 问题按空格分词构造，报告中标注该限制；不静默宣称高召回。
- 同一失败 2 次即 `blocked` + 证据停，不换命令碰运气。
- 不写无断言测试、不跳过测试。
