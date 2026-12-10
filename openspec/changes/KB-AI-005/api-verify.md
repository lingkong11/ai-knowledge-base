# API 签名核验（javap 实证）

核验目的：D2 checkpoint 与恢复 API 开工前确认真实存在，避免凭记忆写代码。工具 `D:/Install/JDK17/bin/javap.exe`；jar `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-graph-core/2.1.0.1/spring-ai-alibaba-graph-core-2.1.0.1.jar`。

## 1. Saver 与 builder

```text
BaseCheckpointSaver      : get(RunnableConfig) / put(RunnableConfig, Checkpoint) / list(RunnableConfig) / release(RunnableConfig)
ManagedCheckpointSaver   : extends BaseCheckpointSaver，managedCheckpointsEnabled() / checkpointStorage(...) / acquireExecutionLease(...)
PostgresSaver            : implements ManagedCheckpointSaver；builder() -> PostgresSaver.Builder
PostgresSaver.Builder    : datasource(DataSource) / createTables(boolean) / createOption(CreateOption)
                           / dropTablesFirst(boolean) / maxCachedThreads(int) / build()
CreateOption             : CREATE_NONE / CREATE_IF_NOT_EXISTS / CREATE_OR_REPLACE
MemorySaver              : implements ManagedCheckpointSaver；builder().managedCheckpoints(boolean).build()
H2Saver.Builder          : jdbcUrl(String) / createOption(h2.CreateOption) / dataSource(DataSource) / build()
```

`PostgresSaver.Builder` 构造器默认 `createOption=CREATE_IF_NOT_EXISTS`、`maxCachedThreads=1024`、`createTables=false`、`dropTablesFirst=false`；`createTables(false)` 会把 createOption 改为 CREATE_NONE。生产必须显式 `createTables(true)`。

## 2. Checkpoint 与配置

```text
Checkpoint.Builder       : id(String) / state(Map<String,Object>) / nodeId(String) / nextNodeId(String) / build()
Checkpoint               : getId() / getState() / getNodeId() / getNextNodeId() / runtimeData()
RunnableConfig.Builder   : threadId(String) / checkPointId(String) / nextNode(String) / resume() / build()
CompiledGraph            : getState(RunnableConfig) / stateOf(RunnableConfig) / updateState(RunnableConfig, Map<String,Object>)
```

恢复入口由 `RunnableConfig.threadId(threadId)` 定位最新 checkpoint；`nextNode` 与 `withResume()` 留给 Day12 HITL，本 change 不调用。

## 3. 结论

- D2=① 可行：Graph Core 自带 `PostgresSaver`，无需自研 `agent_run/step` 表。
- Checkpoint state 可承载 `Map<String,Object>`；默认 serializer 为 `StateGraph.DEFAULT_JACKSON_SERIALIZER`，步骤列表按 `List<Map<String,Object>>` 写入，读取按宽松类型解析。
- 本机未启动 PG；真实 `PostgresSaver` 端到端未执行，证据用 `MemorySaver` / `H2Saver` 覆盖同一 `BaseCheckpointSaver` 接口行为。
