# 深度解读 · ReAct 循环与三重熔断

> 基于真实源码，来源：
> - `E:/repo/org/springframework/ai/spring-ai-model/2.1.0/spring-ai-model-2.1.0-sources.jar`
> - `E:/repo/org/springframework/ai/spring-ai-commons/2.1.0/spring-ai-commons-2.1.0-sources.jar`
> 版本：Spring AI 2.1.0 · 核验日期：2026-12-17
> 配套：[README.md](README.md)（动手主线）

---

## 一、是什么（先建立直觉）

ReAct = **Re**asoning + **Act**ing：模型先"想"（输出一段思考或直接给答案），如果需要外部信息就"做"（调用工具），拿到结果后再"想"……如此循环直到给出最终答案。

用一句人话讲今天做的事：**Day6 你学会了让模型"做一次"，Day7 你要写一个循环让它"想一步做一步地反复来"，同时装三道保险丝防止它失控。**

先看框架给没给你这个循环——这是理解今天的起点：

```java
// ChatModel.java:30 接口声明
public interface ChatModel extends Model<Prompt, ChatResponse>, StreamingChatModel {
    default @Nullable String call(String message) {        // :32 便捷方法
        Prompt prompt = new Prompt(new UserMessage(message));
        Generation generation = call(prompt).getResult();  // :34 内部只调一次 call(prompt)
        return (generation != null) ? generation.getOutput().getText() : "";
    }
    @Override
    ChatResponse call(Prompt prompt);                      // :45 抽象方法——就到这里，没有循环
}
```

**设计要点**：`call(String)` 看起来"帮你做了很多"，其实只是把字符串包成 `Prompt`、调一次 `call(Prompt)`、取文本。**真正的 `call(Prompt)` 是抽象方法（`:45`），框架没有在里面写任何"调工具再回填再调模型"的循环。** 循环这件事，框架明确留给了应用层。这就是为什么 Day7 要你自己写 `while/for`。

---

## 二、三个关键类拆解

今天要认清三个类，它们决定了"护栏能装在哪、不能装在哪"：

| 类 | 作用 | 我们的使用 | 关键源码 |
|---|---|---|---|
| `ChatModel` | 模型调用入口 | 今天 mock，进阶换 `DashScopeChatModel` | `ChatModel.java:30-68` |
| `DefaultToolCallingManager` | 单轮工具执行 + 内置计数护栏 | `executeToolCalls()` 执行一批工具 | `DefaultToolCallingManager.java:205-248` |
| `ToolCallLimits` | 框架的调用次数计数 | 只读源码确认它的盲区 | `ToolCallLimits.java:81-127` |

### 2.1 `DefaultToolCallingManager` 构造器参数（护栏配置从哪来）

2.1 的 Builder 暴露了这些护栏开关（javap 实测签名）：

| Builder 方法 | 作用 | 默认值 | 源码 |
|---|---|---|---|
| `maxCallsPerTool(int)` | 单个工具每轮最多调用次数 | `DEFAULT_MAX_CALLS_PER_TOOL = 40`（`:103`） | `:555` |
| `maxCallsPerTool(String, int)` | 对指定工具单独设上限 | — | `:576` |
| `excludeToolFromLimit(String)` | 某工具不受单工具上限约束 | — | `:588` |
| `maxTotalToolCalls(int)` | 一轮内所有工具调用总上限 | `DEFAULT_MAX_TOTAL_TOOL_CALLS = 150`（`:110`） | `:602` |
| `unlimitedCallsPerTool()` / `unlimitedTotalToolCalls()` | 关掉对应上限 | — | `:568`/`:614` |

**使用场景**：这些是"防失控"的通用护栏——分页拉取、合法重试可能需要同一工具调用几十次，所以默认给到 40/150，很宽松。但注意，它们**只数次数，不认参数**（下一节详述）。

---

## 三、核心源码链路（今天最重要的三张图）

### 3.1 链路一：一次"调模型"到底做什么——证明没有循环

```
用户调 chatModel.call(prompt)
  │
  ├─ call(String) 便捷包装              ChatModel.java:32-36
  │    └─ new Prompt(new UserMessage(...))
  │
  └─ call(Prompt)  ← 抽象方法，到此为止  ChatModel.java:45
       └─ （具体实现 DashScopeChatModel.internalCall 发一次 HTTP 就返回）
```

**结论**：一次 `call(prompt)` = 一次 HTTP 请求 + 一个 `ChatResponse`。**没有任何自动循环。** 想让模型"调完工具接着想"，必须你在外面再调一次 `call(prompt)`——这就是 ReAct 循环的本质：`for` 循环里反复调 `call()`。

### 3.2 链路二：`executeToolCalls()` 是"单轮"执行——证明它不循环

```java
// DefaultToolCallingManager.java:205-248
public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
    return this.doExecuteToolCalls(prompt, chatResponse, null);   // :206
}

private ToolExecutionResult doExecuteToolCalls(...) {
    // 1) 找到第一个含 toolCalls 的 Generation
    Optional<Generation> toolCallGeneration = chatResponse.getResults().stream()
        .filter(g -> !CollectionUtils.isEmpty(g.getOutput().getToolCalls()))  // :222
        .findFirst();
    if (toolCallGeneration.isEmpty()) {
        throw new IllegalStateException("No tool call requested by the chat model"); // :226
    }
    AssistantMessage assistantMessage = toolCallGeneration.get().getOutput();  // :229

    // 2) 执行这一批工具调用
    InternalToolExecutionResult internalToolExecutionResult =
        executeToolCall(prompt, assistantMessage, toolContext, decisions);      // :233

    // 3) 回填成对话历史，然后返回——注意：这里不调模型！
    List<Message> conversationHistory = buildConversationHistoryAfterToolExecution(
        previousMessages, assistantMessage, internalToolExecutionResult.toolResponseMessage()); // :242-243
    return ToolExecutionResult.builder()
        .conversationHistory(conversationHistory)   // :246
        .returnDirect(...)                          // :247
        .build();
}
```

**设计要点**：`executeToolCalls()` 把"执行工具 + 回填消息"打包成一步，返回 `ToolExecutionResult.conversationHistory()`（`:246`）。它**执行完就返回，绝不主动再调模型**。所以 ReAct 循环里这段的正确姿势是：

```
history = manager.executeToolCalls(prompt, response).conversationHistory();
// 然后 for 循环下一轮，把 history 再喂给 call(prompt)
```

### 3.3 链路三：内置计数护栏的盲区——今天为什么要自己判重

这是今天最值得逐行看的一段。框架在**执行每个工具调用前**会做计数检查：

```java
// DefaultToolCallingManager.java:301-326
Map<String, Integer> toolCallCounts = ToolCallLimits.countPriorToolCalls(prompt.getInstructions()); // :301
int totalToolCallCount = toolCallCounts.values().stream().mapToInt(Integer::intValue).sum();        // :302

for (int i = 0; i < toolCalls.size(); i++) {
    AssistantMessage.ToolCall toolCall = toolCalls.get(i);
    String toolName = toolCall.name();                                    // :308  ← 只取了名字
    ...
    totalToolCallCount++;                                                 // :323
    int toolCallCount = toolCallCounts.merge(toolName, 1, Integer::sum);  // :324  ← 按名字累加
    ToolCallLimits.Breach limitBreach =
        this.toolCallLimits.check(toolName, toolCallCount, totalToolCallCount);  // :326
    ...
}
```

再看计数函数本体：

```java
// ToolCallLimits.java:81-91
static Map<String, Integer> countPriorToolCalls(List<Message> instructions) {
    Map<String, Integer> counts = new HashMap<>();
    for (Message message : currentTurnMessages(instructions)) {
        if (message instanceof ToolResponseMessage toolResponseMessage) {   // :84
            for (ToolResponseMessage.ToolResponse response : toolResponseMessage.getResponses()) {
                counts.merge(response.name(), 1, Integer::sum);              // :86  ← 按工具名计数
            }
        }
    }
    return counts;
}
```

超限判定（`:113-127`）：

```java
Breach check(String toolName, int toolCallCount, int totalToolCallCount) {
    if (!this.toolsExcludedFromLimit.contains(toolName)) {
        int maxCallsForTool = this.maxCallsPerTool.getOrDefault(toolName, this.defaultMaxCallsPerTool); // :115
        if (maxCallsForTool != NO_LIMIT && toolCallCount > maxCallsForTool) {   // :116
            return new Breach(toolName, maxCallsForTool, "...exceeded...");
        }
    }
    if (this.maxTotalToolCalls != NO_LIMIT && totalToolCallCount > this.maxTotalToolCalls) { // :123
        return new Breach(null, this.maxTotalToolCalls, "Total tool call limit...");
    }
    return null;
}
```

**三行铁证串起来**：
1. `:308` 只从 ToolCall 取了 `name()`——**`arguments()` 从来没进过计数逻辑**；
2. `:86` 按 `response.name()`（工具名）累加——同一个名字调 100 次就是 100；
3. `:116` 判定只看 `toolCallCount`（次数）> `maxCallsForTool`（默认 40）。

**结论**：假设模型陷入死循环，反复用 `{"employeeId":"E1002"}` 调 `queryLeaveBalance`，框架会认为这是 40 次"正常调用"，直到第 41 次才拦。而实际上第 3 次你就该发现不对劲了。**这就是"计数护栏"和"语义判重"的根本区别——一个问"调了几次"，一个问"是不是在原地打转"。** 路线把 `tool+argsHash` 判重单列为必须掌握，原因就在这。

---

## 四、参数机理：argsHash 为什么要"规范化 + 哈希"

### 4.1 作用 What

给"一次工具调用的参数"算一个**稳定的语义指纹**，用来判断两次调用是不是"同一工具、同一参数"。

### 4.2 原理 How

直接对 JSON 字符串做哈希有个经典陷阱——JSON 的**键顺序和空白不影响语义，但影响字符串**：

```
{"employeeId":"E1002", "days":3}     ← 字符串 A
{ "days": 3, "employeeId" : "E1002"} ← 语义相同
{ "employeeId" : "E1002", "days" : 3 } ← 语义相同
```

如果直接 `hashCode()`，这三个得到三个不同的值 → 死循环换个空格就漏判。所以正确做法是两步：

```
① 规范化（Canonicalization）：把语义等价的 JSON 变成同一个字符串
   本 demo：replaceAll("\\s+", "")  去所有空白
   生产更严谨：解析 JSON → key 排序 → 重新序列化（ObjectMapper ORDER_MAP_ENTRIES_BY_KEYS）
        ↓
② 哈希：对规范化后的字符串算 SHA-256，取前 16 位作指纹
```

规范化后的指纹满足：**语义相同 → hash 相同；语义不同 → hash 几乎必然不同**。实测佐证（README 场景2）：
- `{"employeeId":"E1002"}` 与 `{ "employeeId" : "E1002" }` 去掉空白后字符串完全一致 → hash 同为 `1df2874509d9870c`。

### 4.3 源码传递证据链（键值从哪来）

判重的两个输入都来自框架定义的 `ToolCall` record：

```java
// AssistantMessage.java:171（ToolCall 是 record）
public record ToolCall(String id, String type, String name, String arguments) { ... }
```

- `tc.name()` → record 的 `name` 分量（工具名）
- `tc.arguments()` → record 的 `arguments` 分量（参数 JSON 字符串）

我们拼成 `key = name + "#" + argsHash(arguments)`，正好补上框架 `countPriorToolCalls()` 缺的那一维（参数维度）。

### 4.4 默认值与范围表

| 参数 | 我们 demo 的值 | 生产建议范围 | 依据 |
|---|---|---|---|
| `repeatThreshold`（判重阈值） | 2（场景2） | 2~3 | 合法重试一般 1~2 次，超过就是可疑 |
| `maxRounds`（最大轮次） | 3~5 | 5~15（看业务） | 太短误伤复杂任务，太长烧钱 |
| `maxTokens`（预算） | 100（演示）/ 100000 | 按模型单价和成本预算定 | 真实值来自 `usage.getTotalTokens()` |
| argsHash 长度 | SHA-256 取前16位 | 16~32 位足够，防碰撞 | 全 64 位太长不利日志阅读 |

### 4.3 使用场景表（从场景反推参数）

| 场景 | maxRounds | maxTokens | repeatThreshold | 原因 |
|---|---|---|---|---|
| 简单问答 RAG | 3~5 | 低 | 2 | 轮次少、成本敏感、重复即异常 |
| 多步工具任务（如订票） | 10~15 | 中 | 3~4 | 步骤多，合法同工具调用多，阈值放宽 |
| 创意写作/Agent 探索 | 20+ | 高 | 5+ | 允许更多探索，但仍需兜底 |
| 成本敏感的批量任务 | 收紧 | **重点调这里** | 2 | 钱是首要约束，预算优先熔断 |

### 4.4 面试 30 秒话术

> "我在 ReAct 循环里装了三道护栏。最大轮次兜底防死循环；Token 预算控成本，超了就降级返回已有结果；最关键的是 tool+argsHash 判重——因为 Spring AI 框架内置的 40/150 调用限制只按工具名计数、不看参数，模型用同一参数反复调用的死循环它拦不住，所以我们对 `工具名+规范化后的参数` 做 SHA-256 指纹来判重，在工具执行前就熔断，杜绝重复写操作。"

---

## 五、三道护栏的设计取舍（对应工程能力）

| 维度 | 最大轮次 | Token 预算 | argsHash 判重 |
|---|---|---|---|
| 防的风险 | 无限循环 | 成本失控 | 原地打转 / 重复副作用 |
| 触发时机 | 循环条件（`for` 上限） | 调模型之后 | 执行工具之前 |
| 触发动作 | **熔断**（硬停） | **降级**（给部分结果） | **熔断**（硬停） |
| 是否可恢复 | 否，需人工介入 | 是，可返回已得信息 | 否，说明模型卡住 |
| 参数怎么定 | 业务步骤数 + 余量 | 单次调用成本 × 可接受轮次 | 合法重试次数 + 1 |
| 漏了会怎样 | 理论上永不停 | 账单爆炸 | 重复写操作/卡死循环 |

**为什么 Token 是"降级"而另外两个是"熔断"？** 因为预算耗尽时，模型可能已经产生了部分有用结果，降级能保住这部分价值；而轮次耗尽/判重命中意味着模型逻辑已经失序，继续只会更糟，必须硬停。

**为什么判重一定要在执行前？** 写工具（如提交请假）有副作用。如果先执行再判重，重复的第 N 次写已经落到数据库了，熔断就失去了意义。今天场景里最终余额不变（`{E1001=15, E1002=8}`），正是这条设计纪律的体现。

---

## 六、对应到工程能力的取值点（面试能讲的）

1. **循环边界**：ReAct 循环必须有硬上限，否则一次模型"抽风"就能把 Agent 卡死。上限值 = 预期最多步骤数 + 2~3 的余量。
2. **成本护栏**：Token 是最直接的成本单位。预算要在**每次模型调用后**核对，超了走降级路径返回部分结果，而不是让异常冒泡。
3. **语义判重**：框架的数量护栏 ≠ 语义判重。防"原地打转"必须用 `工具名 + 参数规范化哈希`，且规范化（去空白/key 排序）是判重正确的前提。
4. **副作用安全**：任何判重、校验护栏都必须卡在**写操作执行之前**，否则防不住重复写。
5. **层层兜底**：三道护栏独立、顺序叠加——判重被绕过（场景4 nonce 不同）还有 maxRounds 兜底。生产系统要的就是这种纵深防御。

---

## 七、面试 30 秒话术

> "Spring AI 2.1 只提供单轮的工具调用——`call(Prompt)` 是一次 HTTP，`executeToolCalls()` 执行一批工具就返回，都不带循环。所以 ReAct 循环得应用层自己写。我给它装了三道护栏：最大轮次兜底、Token 预算控成本、还有 tool+argsHash 判重防死循环。特别提一点：框架 2.1 虽有 40/150 的调用次数限制，但它只按工具名计数、不看参数——同参数反复调用在阈值内完全放行，所以语义判重必须自己做，而且要先对参数 JSON 规范化再去哈希，否则空格差异就会漏判。判重卡在工具执行前，杜绝重复写操作落库。"

---

## 八、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| `call(Prompt)` 是抽象方法，无循环 | `ChatModel.java:45` |
| `call(String)` 只是便捷包装，内部单次调用 | `ChatModel.java:32-36` |
| `executeToolCalls()` 单轮执行后返回，不再调模型 | `DefaultToolCallingManager.java:205-248` |
| 找含 toolCalls 的 Generation | `DefaultToolCallingManager.java:220-223` |
| 回填成 conversationHistory 返回 | `DefaultToolCallingManager.java:242-248` |
| 单工具默认上限 40 | `DefaultToolCallingManager.java:103` |
| 总调用默认上限 150 | `DefaultToolCallingManager.java:110` |
| Builder 护栏方法 maxCallsPerTool / maxTotalToolCalls | `DefaultToolCallingManager.java:555` / `:602` |
| 执行前按工具名计数 | `DefaultToolCallingManager.java:301`、`:323-326` |
| `countPriorToolCalls` 只按 `response.name()` 计数，**不看 arguments** | `ToolCallLimits.java:81-91`（关键 `:86`） |
| 超限判定只看次数 | `ToolCallLimits.java:113-127`（关键 `:116`/`:123`） |
| `ToolCall` 是 record(id,type,name,arguments) | `AssistantMessage.java`（javap 实测 `$ToolCall`） |
| `AssistantMessage` 构造器 protected，带 ToolCall 用 builder | `AssistantMessage.java:167`、`:344` |
| 默认计数超限行为 THROW | `DefaultToolCallingManager.java:137` |
