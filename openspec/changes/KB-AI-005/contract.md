# KB-AI-005 契约冻结

冻结时间：2026-12-10（用户指令「开始下一步」进入本 change）。本文件冻结后跨卡按此实现，变更需重走 G1。

## §1 domain 类型（JDK-only）

```java
public record AgentStepRecord(int seq, String node, String toolName,
                              String argsHash, String result, String reason) {}
public record AgentRunState(List<AgentStepRecord> steps, long usedTokens,
                            Map<ToolCallKey, Integer> seenCalls, String nextNode) {}
public record AgentCheckpoint(String threadId, String checkpointId, AgentRunState state) {
    public static AgentCheckpoint empty(String threadId);
}
public interface CheckpointPort {
    void save(AgentCheckpoint checkpoint);
    Optional<AgentCheckpoint> load(String threadId);
    List<AgentCheckpoint> history(String threadId);
}
```

- `empty(threadId)` 的 checkpointId 为空串，state 为 steps 空、usedTokens 0、seenCalls 空、nextNode `"agent"`。
- `load` 找不到时返回 `Optional.empty()`；`history` 返回空列表，不抛异常。
- `AgentRunState` 的 `seenCalls` 键为 `ToolCallKey`，值累计调用次数；adapter 负责与 saver 的字符串键互转。

## §2 TripleBrake 恢复

```java
public AgentRunState snapshot(String nextNode);
public void restore(AgentRunState state);
public long usedTokens();
```

- `snapshot` 返回不可变副本；`restore` 用 steps.size() 回填 budgetGuard 已用步数，用 usedTokens 回填 token，seenCalls 覆盖去重计数。
- `restore(null)` 抛 `IllegalArgumentException`。
- 恢复后 `lastReason` 为 NONE；下一次 `allow` 正常按预算/去重判定。

## §3 AgentSessionUseCase

```java
public ReActCallResult call(String threadId, String toolName, String argsJson);
public Optional<AgentCheckpoint> recover(String threadId);
```

- `call` 先 `load(threadId)`（缺省 `empty`），再 `reAct.restore(state)`，执行 `reAct.call`，把快照写回 `save`。
- 每一步都生成新 checkpointId（UUID），旧 checkpoint 留在 saver 历史中。
- 未知 threadId 从零预算开始；已存在 threadId 恢复步数、token、seenCalls。
- `toolName` 为空或 `threadId` 为空抛 `IllegalArgumentException`，不调用工具。

## §4 saver 配置

```yaml
agent:
  checkpoint:
    provider: ${AGENT_CHECKPOINT_PROVIDER:postgres}
    create-tables: ${AGENT_CHECKPOINT_CREATE_TABLES:true}
```

- `provider=postgres`：构建 `PostgresSaver`，`createOption=CREATE_IF_NOT_EXISTS`，`dropTablesFirst=false`。
- `provider=memory`：构建 `MemorySaver`，仅用于无 DB 启动冒烟；进程退出后状态消失。
- `create-tables=false` 时调用 `createTables(false)`，builder 会把 createOption 置为 CREATE_NONE；生产需预建表。

## §5 HTTP 契约

| 方法 | 路径 | 请求体 | 响应 |
|---|---|---|---|
| POST | `/api/agent/call` | `{"threadId":"t1","tool":"kb_search","argsJson":"{\"query\":\"x\"}"}` | `ReActCallResult`：`{ok,content,reason}` |
| GET | `/api/agent/checkpoint/{threadId}` | 无 | 200 `AgentCheckpoint`；未找到返回 404 |

- `reason` 取 `BrakeReason` 枚举名；无刹车时为 `NONE`。
- 两个端点在 SecurityConfig 放行，与 `/api/eval/**` 同级。
