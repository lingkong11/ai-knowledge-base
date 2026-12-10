# KB-AI-003 Tasks

## T1 — 混合检索 BM25 + 向量 + RRF（Day5 上午）

- Change: KB-AI-003
- Spec: proposal.md SHALL-1/2；contract.md §1/§2/§3
- 目标: 两路召回经 RRF 名次融合，过滤语义与 KB-AI-002 一致。
- 范围: `retrieval/{domain,application,infrastructure}`、`init.sql` 补 `search_vector` 生成列、contract.md 同步。
- 不做: 不改入库管道；不接 Rerank；不接前端。
- 测试先行: `Bm25SqlBuilderTest`（SQL 文本+参数顺序）、`RrfFusionTest`（两路 rank 相反+去重+k 边界）、`HybridRetrievalUseCaseTest`（两路编排+过滤）。
- 实现: `Bm25SqlBuilder`、`RrfFusion`、`HybridRetrievalUseCase`、BM25 候选查询接入 RetrievalConfig、`search_vector` 迁移。
- 验证命令:
  - `mvn -f server/pom.xml -q test -Dtest='Bm25SqlBuilderTest,RrfFusionTest,HybridRetrievalUseCaseTest'`（exit 0）
  - `python <skill>/scripts/dev_loop_lint.py --root . --staged`（零 block）
- DoD: 三测试类全绿；SQL 断言含 tsquery/ts_rank 与下推；融合按名次降序去重；commit `feat(KB-AI-003): T1 ...`。
- 依赖: T1 依赖 KB-AI-002 已冻结的 FilterSpec/RetrievedChunk（已就绪）。

## T2 — Golden Set + Hit Rate 基线（Day5 下午）

- Change: KB-AI-003
- Spec: proposal.md SHALL-3/4/5；contract.md §4
- 目标: 20 条 Golden Set 可复跑，Hit Rate 与失败样本可量化。
- 范围: `evaluation/{domain,application,infrastructure,interfaces}`、`server/src/test/resources/golden-set.json`、`README.md` 评估说明。
- 不做: 不做 Rerank 对比；不改检索实现。
- 测试先行: `HitRateCalculatorTest`（命中/未命中/空召回）、`FailureClassifierTest`（三类各一例）、`EvaluateUseCaseTest`（两次报告一致）。
- 实现: `GoldenCase`、`FailureCase`、`FailureCategory`、`EvalReport`、`HitRateCalculator`、`FailureClassifier`、`EvaluateUseCase`、`GoldenSetLoader`、`EvalController`。
- 验证命令:
  - `mvn -f server/pom.xml -q test -Dtest='HitRateCalculatorTest,FailureClassifierTest,EvaluateUseCaseTest'`（exit 0）
  - `python <skill>/scripts/dev_loop_lint.py --root . --staged`（零 block）
- DoD: 三测试类全绿；20 条 Golden Set 加载成功；报告可复跑；commit `feat(KB-AI-003): T2 ...`。
- 依赖: T1（消费 `HybridRetrievalUseCase` 作为召回函数）。

## G4 — 收口

- 全量理由: change 级收口，需证明两模块合并后无回归。
- 全量: `mvn -f server/pom.xml -q test`、`mvn -f server/pom.xml -q -DskipTests package`、`docker compose config -q`、lint `--staged --dupes`、domain import 检查、契约对齐。
- 覆盖率: 新模块 domain/application 行覆盖 ≥90%，关键基础设施类 ≥90%；JaCoCo 未配置，沿用 KB-AI-002 约定（每行为分支有断言）。
- 合并: 本地 `--no-ff` 到 dev，不 push；evidence.md 按严格模板，merge tree 在合并后回填。
