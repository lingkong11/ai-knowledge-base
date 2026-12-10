# 证据汇总 — KB-AI-003

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-003
- 分支：feat/KB-AI-003（已本地 --no-ff 合并回 dev；基线 dev @ ce7b62d 含 KB-FIX-001）
- 范围：retrieval 混合检索 + evaluation 评估基线 + schema + 配置
- G4 tree：59ff56223a06a5fa5096345513cc6381d17de0d5
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Docker 29.9.3（daemon 未运行）/ Windows；本地仓库 E:\repo
- 复用来源：无

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | Day5 上午 混合检索 BM25+向量+RRF | `Bm25SqlBuilder`（`websearch_to_tsquery('simple',?)` + `ts_rank`，权限下推）+ `PgVectorSqlBuilder`（复用 KB-AI-002）+ `RrfFusion`（按名次 `1/(k+rank)` 融合、去重、score 为融合分）+ `HybridRetrievalUseCase`（两路各自下推+二次过滤再融合） |
| 2 | Day5 下午 20 条 Golden Set + Hit Rate | `golden-set.json`（v1/20 条）+ `GoldenSetLoader` + `OfflineEvalProbe` + `EvaluateUseCase` + `HitRateCalculator` + `FailureClassifier`（NO_RECALL/FILTERED/RANKED_OUT）+ `GET /api/eval/report` |
| 3 | schema | `init.sql` 补 `search_vector tsvector` 生成列 + GIN 索引 |
| 4 | D4 Rerank | 按默认"可砍"未做，不进关键路径 |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q test` | 59ff56223a06a5fa5096345513cc6381d17de0d5 | exit 0，20 测试类 / 60 测试全绿，Skipped 0 |
| 覆盖率 | 本 change 补 7 测试类 25 断言（SQL 3 / RRF 4 / 混合 3 / HitRate 4 / 分类 3 / 评估 3 / 加载 1） | 59ff56223a06a5fa5096345513cc6381d17de0d5 | JaCoCo 未配置（沿用 KB-AI-002 约定）；每个行为分支有断言 |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|com.openai\|jakarta\|com.fasterxml' .../kb/{knowledge,retrieval,evaluation}/domain/` | 59ff56223a06a5fa5096345513cc6381d17de0d5 | 零命中，三个 domain 层均 JDK-only |
| Lint | `dev_loop_lint.py --root . --dupes` | 59ff56223a06a5fa5096345513cc6381d17de0d5 | 0 block，0 warn |
| 契约对齐 | `docker compose --env-file .env.example config -q` | 59ff56223a06a5fa5096345513cc6381d17de0d5 | exit 0；golden-set.json v1/20 条、search_vector 迁移、`/api/eval/**` 放行均与 contract 一致 |
| 规格校验 | T1/T2 各 `--staged` lint + 定向测试 | 59ff56223a06a5fa5096345513cc6381d17de0d5 | 红灯→实现→绿灯，lint clean 后才 commit |
| 构建 | `mvn -f server/pom.xml -q -DskipTests package` | 59ff56223a06a5fa5096345513cc6381d17de0d5 | exit 0，bootJar 230 MB |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : POST /api/search（向量检索）、GET /api/eval/report（评估基线）、POST /api/chat、GET /api/chat/stream、GET /api/health
HEALTH   : 全量测试中 ApplicationContextStartupTest 断言 /api/health 返回 UP（exit 0）
SIZE     : 230 MB（bootJar，含 AI 依赖）
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" mvn -f server/pom.xml -q -DskipTests package
```

**评估基线实测**（GoldenSetLoaderTest 输出，topK=2，可复跑）：
- v1 数据集 20 条，**Hit Rate = 0.8（16/20）**。
- 失败 4 条：NO_RECALL 1 条（"绩效考核周期"全候选无相关文档）、RANKED_OUT 3 条（"发票丢失如何处理"/"试用期考核标准"/"数据导出审批权限"，相关文档在候选内但排在 topK 外）。
- FILTERED 0 条：离线探针无权限过滤维度。
- 两次 evaluate() 返回相等报告（复现性断言通过）。

## 4. 未覆盖与风险

- 真实 pgvector 端到端（BM25 tsvector 查询 + 向量混合召回）未执行：Docker daemon 未运行，沿用 KB-AI-002 约束。SQL 下推用 `Bm25SqlBuilderTest` 文本+参数断言证明，RRF 与融合用纯领域测试证明。需用户起 PG 后补一次端到端。
- 中文 `simple` 配置对无空格整句召回有限：Golden Set 问题按空格/标点切词；基线为离线候选模拟值，非真实引擎指标，接真实 pgvector 后需重测。
- D4 Rerank 按默认可砍未做；如需对比数据另开 change。
- 行覆盖率数值未量化（JaCoCo 未配置，沿用既有约定）。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag、未合并 PR。

## 5. 提交

- 规格 `65d7b8f` `docs(KB-AI-003): 规格、契约冻结与卡表`
- T1 `dc56e7f` `feat(KB-AI-003): T1 BM25 与向量混合检索 RRF 融合`
- T2 `fa22217` `feat(KB-AI-003): T2 Golden Set 与 Hit Rate 基线报告`
- 合并 `0629bcb`（tree `59ff56223a06a5fa5096345513cc6381d17de0d5`）

## 6. 回滚

- 保留分支：feat/KB-AI-003
- 回滚命令：`git revert -m 1 0629bcb`
