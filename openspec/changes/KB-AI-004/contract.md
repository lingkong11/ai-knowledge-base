# KB-AI-004 契约冻结

冻结时间：2026-12-10（用户确认"Rerank 并入 KB-AI-004 的 T0，开工"）。本文件冻结后跨卡按此实现，变更需重走 G1。

## §1 Rerank 端口（T0）

```java
// evaluation.domain（JDK-only）
public interface RerankPort {
    List<RankedDoc> rerank(String query, List<RerankCandidate> candidates, int topN);
}
public record RerankCandidate(String docId, String text) {}
public record RankedDoc(String docId, double score) {}
```

- 只重排不增删：返回的 docId 集合必须等于输入集合（topN 用于截断返回条数，不用于删除候选）。
- 输入 `text` 为文档正文；Golden Set 离线场景由 `OfflineRerankAdapter` 用 docId 自身作 text（确定性，可复跑）。
- `topN > 0`，否则抛 `IllegalArgumentException`。

## §2 Rerank 对比报告（T0）

```java
public record RerankComparison(String datasetVersion, int sampleCount,
                               double beforeHitRate, double afterHitRate,
                               int improvedCases, int regressedCases) {}
```

- `before` = KB-AI-003 基线口径（topK=2 直接取候选前 2）。
- `after` = 先对候选 rerank（topN=候选数），再取前 2 的 Hit Rate。
- improved/regressed 逐 case 比较 before/after 命中布尔。
- 同 version 两次运行产出相等报告（可复跑）。

## §3 工具契约（T1）

```java
// agent.domain（JDK-only）
public interface ToolPort {
    String name();
    String description();
    Class<?> argumentType();          // Bean Validation 注解挂在这个类上
    ToolResult execute(Object args);  // 只在校验通过后调用
}
public record ToolResult(boolean ok, String content, String error) {}
```

- 校验在 `execute` **之前**：`ToolCallUseCase` 用 `jakarta.validation.Validator` 校验 `argumentType()` 实例；失败返回 `ToolResult(false, "", 错误摘要)`，**不调用** `execute`。
- 白名单注册：`ToolRegistry` 只接受已注册 name，未注册直接拒绝。
- 两个工具：`kb_search`（读，参数 `query` 非空）+ `leave_apply`（写，参数 `days` 1–30、`reason` 非空）。

## §4 ReAct 三重刹车（T2）

```java
// agent.domain（JDK-only）
public record AgentBudget(int maxSteps, int maxTokens, int maxDuplicateCalls) {}
public record ToolCallKey(String toolName, String argsHash) {}
```

- 轮次刹车：`maxSteps` 对应框架 `Builder.maxTotalToolCalls`。
- Token 刹车：累计 `TokenUsage.prompt + completion` 超 `maxTokens` → 降级返回明确提示（不是静默停）。
- 去重刹车：`ToolCallKey(toolName, argsHash)`；argsHash 为参数 JSON 规范化（键排序、去空白）后哈希；同一 key 出现次数 > `maxDuplicateCalls` → 熔断。
- 三个刹车都产生**可观察**结果（日志/结果对象里的原因码），不静默吞错。
- D1=①：用 ReactAgent 框架；框架无原生 argsHash 钩子时用 `ToolInterceptor` 最小包装（见 `decisions.md` 风险 #1）。

## §5 检查点（D2，本 change 仅预留）

- 本 change 不落盘 checkpoint；`agent/domain` 预留 `CheckpointPort` 接口但不实现，Day8 接 PG saver。

## §6 配置

- `.env.example` 增 `RERANK_PROVIDER`（mock|dashscope，默认 mock）、`RERANK_MODEL`（默认 `qwen3.7-text-rerank`）、`RERANK_TOP_N`（默认 20）。
- `application.yml` 增对应 `${...:default}` 占位符。
- 无 key 或不配时走 mock，启动与评估不失败。

## §7 端点

- `GET /api/eval/rerank-report` 返回 `RerankComparison`（演示用，SecurityConfig 放行）。
