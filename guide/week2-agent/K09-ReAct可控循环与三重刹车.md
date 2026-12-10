# K09 ReAct 可控循环与三重刹车（Day7，规划中 / KB-AI-004）

> 状态：代码未落地。本文重点讲清 **D1 选①（ReactAgent 框架）** 与 **D1 选项②（Graph Core 显式节点自建循环）** 的差异，以及为什么选①后仍能讲清原理。

## 学什么

ReAct = Reason + Act：模型思考 → 调工具 → 观察结果 → 再思考，循环直到给出最终答案。失控表现两种：**无限重复调用**和**预算爆炸**。三重刹车：

1. **max 轮次**：循环最多 N 轮，超过就停。
2. **Token 上限**：累计 prompt+completion token 超预算就降级或停。
3. **重复调用熔断**：用 `tool + argsHash`（工具名 + 参数规范化哈希）识别"用同样参数反复调同一工具"，命中就熔断。

## D1 两条路线的原理对照（面试核心）

### 选项② — Graph Core 显式节点自建循环（方案建议，用户未选）

自己画状态图，节点是显式的一段逻辑：

```
START → llm节点 → [有tool_call?] ──yes──→ tool节点 ──→ 回到 llm节点
                        └──no──→ END
```

- **为什么可控**：每轮循环都要经过 `llm → tool → llm` 这条边，你可以在边上放一个计数器；`OverAllState` 里存 `iteration`、`totalTokens`、`seenArgsHash`；到达阈值时边不再往回走，转 END。
- **为什么可讲**：循环不是框架黑盒，是你自己定义的图和转移条件。面试可以画出来："这是状态节点，这是条件边，计数器和去重都放在 state 里"。
- **代价**：要自己写节点、边、状态、异常处理，代码量大；容易在边界条件上出 bug（并发调用、工具失败、状态污染）。

### 选项① — ReactAgent 框架（用户选的）

`ReactAgent` 内部其实**就是**一个 Graph Core 图——框架把上面的 llm/tool 节点和循环边封装好了。用 `javap` 核验 `spring-ai-alibaba-agent-framework-2.1.0.1.jar` 的实证结果：

- `ReactAgent.builder()` 返回 `com.alibaba.cloud.ai.graph.agent.Builder`
- 暴露 `getStateGraph()` / `getCompiledGraph()` → **图结构可见可查**，原理能讲
- 暴露 `interrupt(...)` / `getThreadState(threadId)` → 暂停与状态读取原生支持
- `Builder` 原生带刹车钩子：
  - `maxCallsPerTool` — 单工具调用次数上限（对应重复调用熔断的一部分）
  - `maxTotalToolCalls` — 总工具调用上限（对应轮次刹车）
  - `toolExecutionTimeout` — 工具执行超时
  - `toolPermissionPolicy` + `requiresToolConfirmation(...)` — 工具确认策略（对应 K13 的 HITL）
  - `hooks(Hook...)` / `InterruptionHook` — 自定义拦截
  - `contextWindowPolicy` / `checkpointContextCompaction` — 上下文与 token 管理

**结论**：选①不等于放弃可控性。框架的循环仍是 Graph Core 图，三重刹车有原生钩子；`argsHash` 去重若框架没有现成字段，用一个 `ToolInterceptor`（Builder 有 `toolInterceptors`）实现最小包装即可。这是 D1 决策的风险跟踪项（`decisions.md`）。

## 怎么讲

> "项目用的是 ReactAgent 框架，但我能讲清它的原理：它内部就是一个 Graph Core 状态图，llm 节点和 tool 节点通过条件边构成循环，ReactAgent 暴露了 getStateGraph() 可以看到这张图。三重刹车分别对应框架的 maxTotalToolCalls、hooks 里的 token 计量、以及 tool+argsHash 去重。选框架省掉了自建节点的代码，但原理和自建是一样的——因为框架本身就是这么实现的。"

## 计划落点（KB-AI-004 实现时）

- `agent/application/ReActUseCase.java` — 编排入口，配置 Builder 的刹车参数。
- `agent/domain/{Budget,ToolArgsHash,ReActPolicy}.java` — 预算与去重值对象。
- `agent/infrastructure/interceptor/` — `ToolInterceptor` 做 argsHash 去重（若框架无原生支持）。
- 刹车参数从配置读，不硬编码。

## 计划证据（实现后补）

- 无限循环用例：stub 模型永远返回同一个 tool call，断言在 `maxTotalToolCalls` 处停止。
- 预算爆炸用例：构造超长上下文，断言 token 超限时降级。
- 去重用例：同一 `tool+argsHash` 调 3 次，断言第 2 次起被熔断。
- 命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='ReActUseCaseTest,ArgsHashCircuitBreakerTest' test`

## 面试要点

- **追问：为什么选框架还能讲原理？** 答：框架内部是 Graph Core 图，`getStateGraph()` 可见；我按图的节点/边/state 讲，不是背 API。
- **追问：三重刹车分别防什么？** 答：轮次防无限循环，token 防预算爆炸，argsHash 防同参重复调用；前两个是量限，第三个是模式识别。
- **追问：argsHash 怎么算？** 答：工具名 + 参数 JSON 规范化（键排序、去空白）后取哈希，避免键顺序不同绕过去重。
- **追问：和限流熔断（K11）区别？** 答：这里防的是 Agent 自身的逻辑失控，限流熔断防的是外部依赖过载；层次不同。

## 取舍

选框架（D1=①）牺牲一点"代码即讲解"的直观性，换来成熟的图执行、工具注册、确认策略与 checkpoint 集成。补上 `getStateGraph()` 原理图 + `ToolInterceptor` 去重包装，就把面试可讲性找回来了。
