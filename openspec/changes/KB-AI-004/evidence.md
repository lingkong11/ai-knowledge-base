# 证据汇总 — KB-AI-004

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-004
- 分支：feat/KB-AI-004（已本地 --no-ff 合并回 dev；基线 dev @ 0442e69 含 guide 决策库）
- 范围：evaluation Rerank 对比 + agent Tool Calling/三重刹车 + 配置
- G4 tree：d5c0f76205cd82c22ed8bb2d004a8dfd4bfa6655
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Docker 29.9.3（daemon 未运行）/ Windows；本地仓库 E:\repo
- 复用来源：KB-AI-003 的 golden-set.json / EvaluateUseCase / HitRateCalculator；guide/decisions.md 的 D1–D5 决策

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | D4 翻案：Rerank 并入 T0 | `RerankPort` + `OfflineRerankAdapter`（二元字组重叠打分，不读标注答案）+ `DocTopicCatalog`（15 个 docId 的客观主题标签，全局静态）+ `RerankComparisonUseCase`（前后 Hit Rate + 逐例改善/退化）+ `GET /api/eval/rerank-report` |
| 2 | D4 对比数据 | 真实 Golden Set 20 条实测：**Hit Rate 0.8 → 0.85**，改善 2 条、退化 1 条；数字固化为断言，可复跑 |
| 3 | T1 Tool Calling | `ToolPort` + `ToolRegistry`（白名单）+ `ToolCallUseCase`（Bean Validation 前置于 execute）+ 两工具 `kb_search`（读）/`leave_apply`（写，days 1–30） |
| 4 | T2 三重刹车 | `AgentBudget` / `BudgetGuard`（步数+token）/ `ToolCallKey`（argsHash 键排序规范化）/ `TripleBrake`（含同参去重）/ `ReActUseCase`（原因码回显）；`ReactAgentBrakeConfig` 把预算映射到框架 `toolCallLimits` |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q test` | d5c0f762... | exit 0，30 测试类 / 91 测试全绿，Skipped 0 |
| 覆盖率 | 本 change 补 10 测试类 31 断言（Rerank 5 / 对比 3 / 端点 1 / 加载 1 / 校验 3 / 用例 3 / 预算 3 / key 3 / 刹车 4 / 框架映射 3 / ReAct 2） | d5c0f762... | JaCoCo 未配置（沿用既有约定）；每个行为分支有断言 |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|com.openai\|jakarta\|com.fasterxml' .../kb/{knowledge,retrieval,evaluation,agent}/domain/` | d5c0f762... | 零命中，四个 domain 层均 JDK-only |
| Lint | `dev_loop_lint.py --root . --dupes` | d5c0f762... | 0 block，0 warn |
| 契约对齐 | `docker compose --env-file .env.example config -q` | d5c0f762... | exit 0；RERANK_* 4 键、`rerank.*` yml 段、`/api/eval/rerank-report` 放行均与 contract 一致 |
| 规格校验 | T0/T1/T2 各 `--staged` lint + 红灯→实现→绿灯 | d5c0f762... | 红灯确认缺类后实现，lint clean 后才 commit |
| 构建 | `mvn -f server/pom.xml -q -DskipTests package` | d5c0f762... | exit 0，bootJar 230 MB |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : GET /api/eval/rerank-report（Rerank 前后对比）、GET /api/eval/report（基线）、POST /api/chat、GET /api/chat/stream、GET /api/health
HEALTH   : 全量测试中 ApplicationContextStartupTest 断言 /api/health 返回 UP（exit 0）
SIZE     : 230 MB（bootJar，含 AI 依赖）
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" mvn -f server/pom.xml -q -DskipTests package
```

**Rerank 对比实测**（GoldenSetLoaderTest 用真实 20 条 Golden Set，可复跑）：
- topK=2，before **Hit Rate 0.8（16/20）** → after **0.85（17/20）**。
- 改善 2 条、退化 1 条（net +1）。两次 compare() 返回相等报告（复现性断言通过）。
- 打分只用 `DocTopicCatalog` 的客观主题标签与 question 的字组重叠，**不读 relevantDocIds**，评估未被答案污染。
- 若去掉主题标签、直接拿 docId 当文本，实测 0.8 → 0.55（退化 7 条）——证明"没有文档正文时 Rerank 有害"，这也是接真实 PG 后必须用正文重测的原因。

## 4. 未覆盖与风险

- 真实 DashScope `qwen3.7-text-rerank` 调用未执行：无 `RERANK_API_KEY`，且 Golden Set 只有 docId、无文档正文。签名已用 javap 核验（`api-verify.md`），Mock 适配器证明机制；接真实模型+正文后需重测对比。
- 真实 ReactAgent 实例未构建：无模型 key；框架 API 已 javap 实证，`ReactAgentBrakeConfig` 只做参数映射。三重刹车行为由领域 `TripleBrake` 纯测试证明。argsHash 去重由领域层承担（框架无现成字段），未做 `ToolInterceptor` 包装（D1 风险跟踪项，需在接真实 Agent 时补）。
- D2 checkpoint 本 change 只跑通预算配置，未落盘；Day8 需起 PG 接 `Builder.saver(BaseCheckpointSaver)`（Docker daemon 当前未运行）。
- D5 前端全量页面属第 3 周，本 change 未碰前端；演示仍以 API 为主。
- 行覆盖率数值未量化（JaCoCo 未配置，沿用既有约定）。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag。

## 5. 提交

- 规格 `fbaacb0` `docs(KB-AI-004): 规格、契约冻结与卡表`
- T0 `38d1eae` `feat(KB-AI-004): T0 Rerank 与前后 Hit Rate 对比`
- T1 `ec94396` `feat(KB-AI-004): T1 Tool Calling 两工具与前置校验`
- T2 `96c0d4a` `feat(KB-AI-004): T2 ReAct 三重刹车与框架映射`
- 合并 `0ca7120`（tree `d5c0f76205cd82c22ed8bb2d004a8dfd4bfa6655`）
- 证据 `7de1dfc` `docs(KB-AI-004): G4 证据与 API 签名核验`

## 6. 回滚

- 保留分支：feat/KB-AI-004
- 回滚命令：`git revert -m 1 0ca7120`
