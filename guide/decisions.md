# 决策记录（D1–D5）

来源：`技术方案-v2.md` §12「需用户确认的决策点」。用户于 2026-12-10 拍板，本文件是决策的唯一权威记录，后续实现与此冲突时以本文件为准。

| # | 决策点 | 用户选择 | 方案原建议 | 差异与影响 |
|---|---|---|---|---|
| D1 | ReAct 实现 | **① ReactAgent 框架** | ② Graph Core 显式节点自建循环 | 与建议相反。取框架的成熟能力，但"三重刹车可控可讲"的教学诉求改由 `guide/week2-agent/K09` 用原理文档补齐；实现上仍需验证框架是否暴露 max 轮次 / Token 上限 / 去重熔断三个钩子，若某钩子不可配，需在该点做最小自建包装。 |
| D2 | Checkpoint | **① Graph Core managed checkpoint（PostgreSQL）** | ① | 一致。落 `threadId` → step / tool call / result，重启续跑。**环境约束**：本机 Docker daemon 未运行、无 PG 实例，Day8 的真实验中途会卡环境，需先起 compose 的 PG 或显式标注为未覆盖。 |
| D3 | 权限预过滤 | ①（此前已确认，2026-12-10 KB-AI-002 开工时） | ① | 一致。已落地于 KB-AI-002，`PgVectorSqlBuilder` / `Bm25SqlBuilder` 均为 SQL WHERE 下推 + Java 二次校验。 |
| D4 | Rerank | **做** | 可砍 | 与建议相反。原计划 Day5 可选、标 `[可砍]`；现升级为必须交付。KB-AI-003 已收口且未做 Rerank，需补一个 change（建议 `KB-AI-004` 前插入 `KB-AI-003a` 或并入 KB-AI-004 的 T0）产出"Rerank 前 / 后 Hit Rate 对比数据"，并写回 `golden-set.json` 基线报告。 |
| D5 | 前端范围 | **① 沿用 client/ 全量页面（按 ui-prototype 落地）** | ① | 一致。第 3 周需按 ui-prototype 全量页面实现，Demo 走真实交互；不能再以 curl / 极简 HTML 替代演示。 |

## 决策变更台账

| 日期 | 变更 | 影响 |
|---|---|---|
| 2026-12-10 | D1 由待定 → ①；D2 由待定 → ①；D4 由"默认可砍" → 做；D5 由待定 → ① | D4 是唯一翻案项，追加 Rerank change；D1 追加 ReAct 原理讲解文档以保面试可讲性 |

## 待跟踪风险

1. **D1 框架钩子验证**：ReactAgent 是否支持三重刹车全部可配。验证动作放在 KB-AI-004 G1，若不支持则需要在框架外层加受控包装（属于 D1 选择 ① 的必要补丁，不算翻案）。
2. **D2 环境依赖**：PG 未起，checkpoint 的真实"重启续跑"演示无法在当时验证。需提前起 `docker compose up -d postgres`，或把该项记为 environment-blocked。
3. **D4 增量范围**：Rerank 需明确模型（DashScope 是否有在售 rerank 模型、维度/长度限制）与评估口径（对 topN 重排后再取 topK，N 与 K 的取值），在补 change 的 contract 里冻结。
