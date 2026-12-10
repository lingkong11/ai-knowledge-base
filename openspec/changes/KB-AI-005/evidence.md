# 证据汇总 — KB-AI-005

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-005（Day8：Agent 状态落盘与重启恢复）
- 分支：feat/KB-AI-005（已本地 `--no-ff` 合并回 dev；基线 dev @ 6325312）
- 范围：Graph managed checkpoint 落盘 + 三重刹车恢复 + threadId 会话端点 + 配置
- G4 tree：cad243eafcbc749237b89ad61ad1abc2dd9a8541
- merge commit：a8c7399
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Docker 29.9.3（daemon 未运行）/ Windows；本地仓库 E:\repo
- 决策来源：guide/decisions.md 的 D2=①（Graph Core managed checkpoint，PostgreSQL）；api-verify.md 的 javap 实证

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | D2 checkpoint 落盘 | domain 新增 `AgentCheckpoint`/`AgentRunState`/`AgentStepRecord`/`CheckpointPort`（JDK-only）；infrastructure `GraphCheckpointAdapter` 用 Graph Core `BaseCheckpointSaver` 承载 `Map<String,Object>` 状态往返与 history；`CheckpointConfig` 按 provider 构造 `PostgresSaver`/`MemorySaver` |
| 2 | 生产配置不删表 | `provider=postgres` 用 `createTables(true)` + `createOption=CREATE_IF_NOT_EXISTS` + `dropTablesFirst=false`；`provider=memory` 供无 DB 启动冒烟；`application.yml` 与 `.env.example` 同步 `AGENT_CHECKPOINT_*` |
| 3 | threadId 重启恢复 | `BudgetGuard.restore` + `TripleBrake.snapshot/restore/recordStep/usedTokens/stepCount`：用 steps.size() 回填步数、usedTokens 回填 token、seenCalls 覆盖去重；`ReActUseCase` 记录步骤并委托快照 |
| 4 | 会话续跑与端点 | `AgentSessionUseCase.call/recover`：load → restore → call → save，每步新 UUID checkpointId 留历史；`POST /api/agent/call` 与 `GET /api/agent/checkpoint/{threadId}`，SecurityConfig 放行 `/api/agent/**` |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | cad243e... | exit 0，35 测试类 / 108 测试全绿，Skipped 0 |
| 覆盖率 | 本 change 新增 5 测试类 / 17 测试（GraphCheckpointAdapterTest、CheckpointConfigTest、TripleBrakeRestoreTest、AgentSessionUseCaseTest、AgentControllerTest） | cad243e... | JaCoCo 未配置（沿用既有约定）；每个行为分支有断言，无占位符 |
| T1 定向 | `mvn ... -Dtest='GraphCheckpointAdapterTest,CheckpointConfigTest' test` | 41e01dc | 红灯 exit 1（缺类）→ 绿灯 exit 0 |
| T2 定向 | `mvn ... -Dtest='TripleBrakeRestoreTest,AgentSessionUseCaseTest,AgentControllerTest' test` | dd69323 | 红灯 exit 1（缺 snapshot/restore/用例）→ 绿灯 exit 0（**由用户本机执行回报**） |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|jakarta\|com.fasterxml' .../agent/domain/` | cad243e... | 零命中，agent domain 层 JDK-only |
| Lint | `dev_loop_lint.py --root . --staged` + `--dupes` | cad243e... | 0 block，0 warn；卡表流程重复改为指向 KB-AI-004 卡表 |
| 契约对齐 | `application.yml` + `.env.example` + `SecurityConfig` 对照 contract §4/§5 | cad243e... | provider/create-tables 键一致，两端点放行同级 `/api/eval/**` |
| 规格校验 | T1/T2 `--staged` lint + 红灯→实现→绿灯 | 各卡 | lint clean 后才 commit |
| 构建 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package` | cad243e... | exit 0，bootJar 230 MB |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : POST /api/agent/call、GET /api/agent/checkpoint/{threadId}（新增）；GET /api/eval/rerank-report、GET /api/eval/report、POST /api/chat、GET /api/chat/stream、GET /api/health（沿用）
HEALTH   : 全量测试中 ApplicationContextStartupTest 断言 /api/health 返回 UP（exit 0）
SIZE     : 230 MB（bootJar，含 AI 依赖）
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package
```

**恢复语义实测**（领域纯测试 + 适配器往返）：
- 跨实例恢复步数/token/去重：source 记录 1 步、30 token、1 次同参调用后 snapshot，target.restore 后 stepCount=1、usedTokens=30、同参 allow 被去重拦截；恢复后 `lastReason=NONE`。
- `empty(threadId)` 起点：checkpointId 空串、steps 空、usedTokens 0、nextNode=`agent`；未知 threadId 从零预算。
- `GraphCheckpointAdapter` 用 `MemorySaver` 与 `H2Saver` 两种 saver 验证 save/load/history 往返，覆盖同一 `BaseCheckpointSaver` 接口行为。

## 4. 未覆盖与风险

- 真实 `PostgresSaver` 端到端未执行：本机 Docker daemon 未运行、无 PG 实例；`provider=postgres` 仅做 builder 参数与配置分支验证，真实落盘/跨进程恢复需起 PG 后重测。`api-verify.md` 已用 javap 实证 `PostgresSaver implements ManagedCheckpointSaver` 及 builder 默认值，避免凭记忆实现。
- 恢复与框架 Graph 的接线：`AgentSessionUseCase` 的恢复由领域 `TripleBrake` 承担；未把 `RunnableConfig.threadId/checkPointId` 接到真实 `CompiledGraph.getState/stateOf`（需真实 ReactAgent 实例与模型 key），`nextNode`/`withResume()` 留给 Day12 HITL。
- T2 绿灯命令在 agent 侧多次被权限审批超时拦截，最终由用户在本机执行回报 `EXIT=0`；红灯证据由 agent 侧跑出。
- 行覆盖率数值未量化（JaCoCo 未配置，沿用既有约定）；新增 5 测试类、17 个测试，每个行为分支有断言。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag。

## 5. 提交

- 规格 `bd5ad5c` `docs(KB-AI-005): 规格、契约冻结与卡表`
- T1 `41e01dc` `feat(KB-AI-005): T1 Checkpoint 落盘与 saver 配置`
- T2 `dd69323` `feat(KB-AI-005): T2 状态恢复与 Agent 会话端点`
- 收口修复 `2828698` `docs(KB-AI-005): 去重卡表流程并补齐 checkpoint 环境变量`
- 合并 `a8c7399`（tree `cad243eafcbc749237b89ad61ad1abc2dd9a8541`）

## 6. 回滚

- 保留分支：feat/KB-AI-005
- 回滚命令：`git revert -m 1 a8c7399`
