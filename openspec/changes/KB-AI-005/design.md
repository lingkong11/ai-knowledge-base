# KB-AI-005 方案

## 模块边界

```text
agent.domain       AgentCheckpoint / AgentRunState / AgentStepRecord / CheckpointPort
agent.application  ReActUseCase（增加 snapshot/restore）/ AgentSessionUseCase
agent.infrastructure GraphCheckpointAdapter / CheckpointConfig
agent.interfaces   AgentController / AgentDtos
```

domain 只使用 JDK 类型；Graph Core 类型只出现在 infrastructure。application 通过 `CheckpointPort` 访问持久化，不感知 saver 实现。

## 状态映射

`AgentRunState` 落到 Graph Core `Checkpoint.state` 的键：

| 键 | 值 | 类型 |
|---|---|---|
| `kb.agent.threadId` | threadId | String |
| `kb.agent.checkpointId` | checkpointId | String |
| `kb.agent.nextNode` | nextNode | String |
| `kb.agent.usedTokens` | 累计 token | Long |
| `kb.agent.seenCalls` | `toolName|argsHash` → 次数 | Map<String,Integer> |
| `kb.agent.steps` | 步骤列表（seq/node/tool/argsHash/result/reason） | List<Map<String,Object>> |

`BrakeReason` 以 `name()` 字符串写入，避免 Jackson 反序列化枚举依赖。`ToolCallKey` 以 `toolName + "|" + argsHash` 作为 map key，load 时按第一个 `|` 拆分。

## saver 选型

- 生产：`PostgresSaver.builder().datasource(ds).createTables(true).createOption(CREATE_IF_NOT_EXISTS).dropTablesFirst(false).build()`。
- 本机启动冒烟：`agent.checkpoint.provider=memory` → `MemorySaver`，避免无 PG 时启动失败。
- 测试持久化：`H2Saver.builder().jdbcUrl("jdbc:h2:mem:kb_checkpoint;DB_CLOSE_DELAY=-1").createOption(CREATE_IF_NOT_EXISTS).build()`，用于跨 adapter 实例的恢复断言。

## 测试策略

- T1 红灯：`GraphCheckpointAdapterTest`（MemorySaver/H2Saver 写入-读取-历史）、`CheckpointConfigTest`（生产参数与 provider 分支）。
- T2 红灯：`TripleBrakeRestoreTest`（预算与去重回填）、`AgentSessionUseCaseTest`（同 threadId 续跑与熔断）、`AgentControllerTest`（端点）。
- 绿灯后跑全量 `mvn -f server/pom.xml -q test`，并记录 exit code。

## 风险与回滚

- 风险：Graph Core 默认 Jackson serializer 对 Map 内嵌 List 的还原类型可能是 `LinkedHashMap`；adapter 全部用 `Number`/`String`/`Map` 宽松读取，不假设具体实现类。
- 风险：生产 PG 表由 saver 自动创建，若 DBA 禁止 DDL，需设 `AGENT_CHECKPOINT_CREATE_TABLES=false` 并预建表；本次未覆盖真实 PG。
- 回滚：保留 `feat/KB-AI-005`；合并后执行 `git revert -m 1 <merge>`；checkpoint 表保留，不随代码回滚删除。
