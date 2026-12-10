# KB-AI-007 契约冻结

冻结时间：2026-12-10（用户指令「Day12 HITL 的 nextNode/withResume 也做了」进入本 change）。本文件冻结后跨卡按此实现，变更需重走 G1。

## §1 domain 类型（JDK-only）

```java
public enum ApprovalDecision { ALLOW, REVIEW }

public interface ApprovalPolicy {
    ApprovalDecision decide(String toolName);
}

public record PendingApproval(String threadId, String toolName, String argsJson) {}
```

- `ApprovalPolicy.decide` 对写工具（`leave_apply`）返回 `REVIEW`，对读工具（`kb_search`）返回 `ALLOW`；未知工具默认 `ALLOW`（不阻断读类扩展）。
- `PendingApproval` 三个字段均不可为 null/blank；构造时校验。

## §1.1 BrakeReason 扩展（复用既有结果码字段）

```java
public enum BrakeReason { NONE, MAX_STEPS, TOKEN_BUDGET, DUPLICATE_CALL, PAUSED, REJECTED }
```

- `ReActCallResult.reason` 沿用 `BrakeReason` 类型；HITL 新增 `PAUSED`（pause 时）与 `REJECTED`（拒绝时）两个枚举值，不引入并行结果类型。
- `BrakeReason` 语义从"刹车原因码"扩为"停止原因码"：既有刹车与 HITL 暂停都在此回显，避免静默停止。

## §2 pause 状态（AgentRunState.nextNode 标记）

```java
AgentRunState.nextNode = "approval:pending"   // pause 时
AgentRunState.nextNode = "agent"              // 批准/拒绝后
```

- pause 不修改 `steps` / `usedTokens` / `seenCalls`；仅写 `nextNode` 标记并附 `PendingApproval`。
- `PendingApproval` 随 checkpoint 落入 `GraphCheckpointAdapter` 的 state map 键 `kb.agent.pendingApproval`（`Map<String,Object>`：threadId/toolName/argsJson）；load 时宽松还原。
- 每次状态变更生成新 checkpointId（UUID），旧 checkpoint 保留历史。

## §3 AgentSessionUseCase 扩展

```java
public ReActCallResult call(String threadId, String toolName, String argsJson);  // 含 pause 分支
```

- `call` 先按 policy 判定：REVIEW 且当前无 pending → pause 落盘并返回 `ReActCallResult(false, "...", "PAUSED")`；已有 pending 时再次 call 同 threadId 抛 `IllegalArgumentException`。
- ALLOW 路径保持 KB-AI-005 语义不变（load → restore → call → save，每步新 UUID）。
- `ReActCallResult.reason` 新增取值 `PAUSED`（与既有 `NONE` / `DUPLICATE_CALL` / `TOKEN_BUDGET` 等并存）。

## §4 ApprovalUseCase

```java
public ReActCallResult approve(String threadId);
public ReActCallResult reject(String threadId);
public Optional<PendingApproval> pending(String threadId);
```

- `approve`：load checkpoint，取 pending；调用 `reAct.call(pending.toolName(), pending.argsJson())` 续跑；save 时 `nextNode="agent"`、清空 pending；返回工具结果。
- `reject`：load checkpoint，取 pending；不调用工具；save 时 `nextNode="agent"`、清空 pending；返回 `ReActCallResult(false, "审批已拒绝: " + toolName, "REJECTED")`。
- 无 pending 或 threadId 空白：抛 `IllegalArgumentException`，由控制器映射 404 / 400。
- 批准/拒绝经过 `TripleBrake` 判定（与正常调用一致）；若刹车触发，返回对应 reason 且不落 pending。

## §5 Graph 恢复配置（infrastructure）

```java
public RunnableConfig pauseConfig(String threadId, String checkpointId);
public RunnableConfig approveConfig(String threadId, String checkpointId, PendingApproval approval);
public RunnableConfig rejectConfig(String threadId, String checkpointId, PendingApproval approval, String reason);
```

- `pauseConfig`：`RunnableConfig.builder().threadId(threadId).checkPointId(checkpointId).nextNode("approval").build()`。
- `approveConfig` / `rejectConfig`：基于 pause config，`.resume()` + `.addHumanFeedback(InterruptionMetadata.builder().nodeId("approval").addToolFeedback(...result=APPROVED/REJECTED...).build())`。
- 只构造配置对象，不调用 `CompiledGraph.invoke`；真实 Graph 续跑列为未覆盖项。

## §6 HTTP 契约

| 方法 | 路径 | 请求体 | 响应 |
|---|---|---|---|
| POST | `/api/agent/call` | `{"threadId":"t1","tool":"leave_apply","argsJson":"{\"days\":2,\"reason\":\"病假\"}"}` | 写工具返回 `PAUSED`，读工具返回原结果 |
| GET | `/api/agent/pending/{threadId}` | 无 | 200 `PendingApproval`；无 pending 返回 404 |
| POST | `/api/agent/approve` | `{"threadId":"t1","action":"approve\|reject"}` | 200 `ReActCallResult`；无 pending 返回 404 |

- `action` 只接受 `approve` / `reject`；其他值返回 400。
- 三个端点在 SecurityConfig 放行（`/api/agent/**` 已覆盖）。
- 不改 KB-AI-005 的 `POST /api/agent/call` 与 `GET /api/agent/checkpoint/{threadId}` 既有语义（仅 call 增 pause 分支）。
