# K07 Golden Set 与 Hit Rate 基线（Day5 下午，KB-AI-003）

## 学什么

- **Golden Set**：20 条标注样本，每条含 `question` / `relevantDocIds` / `candidates`（模拟召回序列），落 `server/src/main/resources/golden-set.json`，version 化可复跑。
- **Hit Rate**：`命中数 / 总数`；命中 = topK 结果中至少一个 docId 属于 `relevantDocIds`。本基线 topK=2。
- **失败三分类**：
  - `NO_RECALL`：相关文档根本没被召回（召回策略问题）
  - `FILTERED`：召回了但被权限过滤剔除（过滤策略问题）
  - `RANKED_OUT`：召回了、也在权限内，但排在 topK 外（排序问题）
- 没有基线就没有"优化"——Rerank 是否需要，必须由前后对比数据回答。

## 怎么讲

> "我先做了 20 条 Golden Set 再谈优化。当前基线 Hit Rate 是 0.8，16 条命中、4 条失败：1 条 NO_RECALL、3 条 RANKED_OUT。失败分类很重要——NO_RECALL 要改召回策略，RANKED_OUT 才轮得到 Rerank。D4 用户决定做 Rerank，正好用这个基线做前后对比。"

## 代码落点

- `evaluation/domain/{GoldenCase,ProbeResult,FailureCategory,FailureCase,HitRateCalculator,FailureClassifier,EvalReport}.java` — 领域模型与 JDK-only 计算。
- `evaluation/application/EvaluateUseCase.java` — 编排评估，同 version 两次运行返回相等报告。
- `evaluation/infrastructure/{GoldenSetLoader,OfflineEvalProbe,EvalConfig}.java` — Jackson 读 JSON、离线探针、Bean 装配。
- `evaluation/interfaces/EvalController.java` — `GET /api/eval/report`。
- `server/src/main/resources/golden-set.json` — 20 条样本。

## 证据

- 实测基线：**Hit Rate 0.8（16/20）**；4 条失败 = 1 NO_RECALL + 3 RANKED_OUT。数字由 `GoldenSetLoaderTest` 实跑输出，非手算。
- `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='HitRateCalculatorTest,FailureClassifierTest,EvaluateUseCaseTest,GoldenSetLoaderTest' test`
- `curl http://localhost:8080/api/eval/report` 可复跑（需服务启动）。

## 面试要点

- **追问：为什么不用准确率？** 答：RAG 检索阶段关心"相关文档有没有进 topK"，不是分类正误；Hit Rate 直接对应这个目标。
- **追问：失败样本怎么反推优化？** 答：NO_RECALL 多 → 改分块或加 BM25；RANKED_OUT 多 → 才考虑 Rerank；FILTERED 多 → 检查权限条件是否过严。
- **追问：基线是真实引擎指标吗？** 答：不是，是 Golden Set 自带候选序列的离线模拟值，已在 evidence 如实标注；真实 PG 起来后需重新测。

## 取舍

离线探针让评估在无 PG 环境下也能跑出可复现数字，代价是它不代表真实引擎表现。20 条样本量小、便于讲解，统计置信度有限——面试里讲清这个边界比吹高数字更可信。
