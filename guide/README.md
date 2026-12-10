# guide — 知识点与面试要点

把三周开发计划里的每个知识点整理成一份可独立复习的文档。每篇结构统一：**学什么 → 怎么讲 → 代码落点 → 证据 → 面试要点 → 取舍**。

- 来源：`开发计划-v2.md` §5 学习路线、`技术方案-v2.md`。
- 决策：`decisions.md`（D1–D5 的拍板结果与影响）。
- 原则：已落地的知识点引用真实代码路径与实测数据；未落地的明确标"规划中"，不编造实现。
- 代码路径相对项目根目录 `E:/workspace/ai-knowledge-base`。

## 知识点索引

### 第 1 周 · RAG 链路（已落地 KB-AI-000/001/002/003）

| 编号 | 知识点 | 对应天 | 落地状态 |
|---|---|---|---|
| [K01](week1-rag/K01-模型调用标准抽象.md) | 模型调用为什么要用标准抽象 | Day1 | 已落地 |
| [K02](week1-rag/K02-真流式与韧性.md) | 真流式与 resilience | Day2 | 已落地 |
| [K03](week1-rag/K03-Prompt结构化.md) | Prompt 工程的结构化 | Day3 | 已落地 |
| [K04](week1-rag/K04-离线入库与幂等.md) | 解析→分块→Embedding→pgvector | Day4 上午 | 已落地 KB-AI-002 |
| [K05](week1-rag/K05-权限预过滤下推.md) | 权限预过滤为什么必须 SQL 下推 | Day4 下午 | 已落地 KB-AI-002 |
| [K06](week1-rag/K06-混合检索与RRF.md) | BM25 + 向量 + RRF 融合 | Day5 上午 | 已落地 KB-AI-003 |
| [K07](week1-rag/K07-评估基线与HitRate.md) | Golden Set 与 Hit Rate 基线 | Day5 下午 | 已落地 KB-AI-003 |

### 第 2 周 · Agent 工程化（规划中，KB-AI-004 起）

| 编号 | 知识点 | 对应天 | 落地状态 |
|---|---|---|---|
| [K08](week2-agent/K08-工具调用闭环.md) | 工具调用的闭环与前置校验 | Day6 | 规划中 |
| [K09](week2-agent/K09-ReAct可控循环与三重刹车.md) | ReAct 可控循环与三重刹车 | Day7 | 规划中（含 D1 原理对照） |
| [K10](week2-agent/K10-状态落盘与断点恢复.md) | Checkpoint 与 threadId 续跑 | Day8 | 规划中（D2） |
| [K11](week2-agent/K11-工程化映射.md) | LLM 在事务外 / 限流 / Token 降级 | Day9 | 规划中 |
| [K12](week2-agent/K12-失败演练.md) | 三类失败兜底 | Day10 | 规划中 |

### 第 3 周 · 交付与表达（规划中）

| 编号 | 知识点 | 对应天 | 落地状态 |
|---|---|---|---|
| [K13](week3-delivery/K13-端到端与审批边界.md) | 端到端与 HITL 审批边界 | Day11–12 | 规划中 |
| [K14](week3-delivery/K14-可演示性.md) | 可演示性与演示脚本 | Day13–14 | 规划中 |
| [K15](week3-delivery/K15-面试表达.md) | 五段式表达结构 | Day15 | 规划中 |

### 横切知识点

| 编号 | 知识点 | 落地状态 |
|---|---|---|
| [K16](crosscutting/K16-DDD与端口适配器.md) | DDD 限界上下文与开闭原则 | 已落地（结构约束） |
| [K17](crosscutting/K17-pgvector与tsvector.md) | pgvector 与 tsvector 两路检索的数据基础 | 已落地 KB-AI-002/003 |
| [K18](crosscutting/K18-配置分层与密钥.md) | 配置分层与密钥脱敏 | 部分落地（env 分层） |

## 面试五段速查（Day15）

| 段 | 主题 | 对应知识点 | 一句话骨架 |
|---|---|---|---|
| 1 | RAG 基线 | K04/K05/K06/K07 | 先有 20 条 Golden Set 的 Hit Rate 0.8，才谈优化 |
| 2 | 权限预过滤 | K05 | 过滤条件必须进 SQL WHERE，后置既漏召回又越权 |
| 3 | Agent 熔断 | K08/K09 | 三重刹车 + `tool+argsHash` 识别死循环 |
| 4 | 状态落盘 | K10 | 无状态 Agent 无法断点续跑，也无法审计 |
| 5 | Token 降级 | K11 | Interceptor 计量 + LLM 在事务外的工程原因 |

每段统一结构：**问题 → 方案 → 证据（命令/指标）→ 取舍**。证据优先用可复跑的命令和实测数字，不用形容词。
