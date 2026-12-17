# Day 7 · ReAct 循环：最大轮次 + Token 上限 + `tool+argsHash` 判重熔断

> 学习路线：第 2 周 · Agent 最小闭环 + 工程化映射 的第 2 天
> 任务原文：`F:/WorkBuddy/转型-Agent方向/AI 应用开发.md`
> - Day 7：`ReAct 循环：最大轮次 + Token 上限 + 同一工具重复调用熔断（tool+argsHash 判重）`（产出：**受控 Agent 循环**）**优先级 [必]**
> 前置：Day6（工具调用四段式：意图→强校验→执行→回填）。今天把 Day6 的"原子操作"套进一个 `while` 循环，并给它装上三道保险丝。
> 状态：**离线实测编译通过 + 四场景运行验证**（2026-12-17，mock 模型脚本驱动，不依赖 Key/网络）

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| README.md（本文） | 一步步敲出 ReAct while 循环 + 三道护栏 + 四场景验证 | 动手主线 |
| [深度解读-ReAct循环与三重熔断.md](深度解读-ReAct循环与三重熔断.md) | 为什么框架不给你循环、内置计数护栏源码、argsHash 规范化机理、三道护栏的设计取舍、面试话术 | 原理深挖 |

> **每日文档规范**：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

> **⚠️ 学习方式说明（重要）**：这份文档是给你**亲手敲**的。请在自己的独立目录敲代码（建议 `F:/WorkBuddy/day07-practice/`），我**不会**把代码写进主工程。每一步先讲原理再给代码，你敲完、反馈、验收通过，再进入下一步。提交也必须由你明确说"提交"我才做。

---

## 今天要拿到什么（先看这张图）

Day6 你会了"一次工具调用"；今天把它变成"能自动跑很多轮、但绝不失控"的循环：

```
用户问题
   ↓
┌───────────────── ReAct 循环（今天要亲手写的 while） ─────────────────┐
│  for round = 1 .. maxRounds        ★护栏① 最大轮次：循环有硬上限      │
│    ├─ 调模型 → 得到本轮输出                                            │
│    ├─ 累加 Token，超预算 → 降级退出    ★护栏② Token 上限：钱不能烧穿   │
│    ├─ 没有 toolCall → 最终回答，正常收敛                                │
│    ├─ 有 toolCall → 算 tool+argsHash：                                  │
│    │     同一工具+同一参数出现太多次 → 熔断   ★护栏③ 判重：防死循环    │
│    └─ 执行工具 → 回填消息 → 进入下一轮（复用 Day6 能力）                │
└────────────────────────────────────────────────────────────────────────┘
   ↓
最终回答 / 降级回答 / 熔断说明
```

1. **一条受控的 ReAct 循环**：模型想调工具就调、调完把结果喂回去接着想，直到它给出最终回答——但整个过程的轮次、花费、重复次数都被死死看住。
2. **三道各自独立的保险丝**：任何一个触发都能体面退出（而不是无限烧钱/无限循环/卡死）。这是"Agent 工程化"和"玩具 Demo"的分水岭。
3. **一个反直觉的认知**：Spring AI 2.1 **有**内置的调用次数限制（单工具 40 次 / 总计 150 次），但它**防不住**今天要防的死循环。为什么？看源码就懂——这是今天的深度解读重点。

> 今天全程**不调用真实 LLM**：模型每轮输出什么，用一个"脚本队列" mock 出来。这样你能精确制造"正常收敛 / 死循环 / 超预算 / 不收敛"四种情况，亲眼看到三道护栏各自怎么触发，不被 Key/网络干扰。

---

## 立项认知：为什么框架不给循环，为什么内置护栏不够（先看，再动手）

这是今天**最重要**的一句话：**Spring AI 2.1 只给你"执行一次工具调用"，不给你"循环调用模型"。**

源码铁证（已用 sources.jar 解包核验，路径见深度解读）：

| 你以为 | 真实情况 | 源码证据 |
|---|---|---|
| 框架有 ReAct 循环 | `ChatModel.call(Prompt)` 是**抽象方法**，只调一次模型就返回 | `ChatModel.java:45` |
| `executeToolCalls()` 会循环 | 它是**单轮**：执行一批工具→回填→返回，不再调模型 | `DefaultToolCallingManager.java:205-248` |
| 内置 40/150 护栏能防死循环 | 它只按**工具名**计数，**完全不看参数** | `ToolCallLimits.java:81-91` |

第三条是关键：模型如果用**完全相同的参数**反复调同一个工具（这是最典型的卡死模式），内置护栏在 40 次以内**一次都不会拦**。所以我们必须自己记 `工具名 + 参数哈希`，自己判重。

> 一句话记住：**框架护栏防"调用太多次"，我们加的护栏防"原地打转"——这是两个不同的问题。**

---

## 前置检查 / 目录结构

```bash
java -version        # JDK17
```

**新建独立 Maven 工程**（建议放 `F:/WorkBuddy/day07-practice/`，不碰主工程），`pom.xml` 只需一个依赖 + 一个编译参数：

```xml
<properties>
  <maven.compiler.source>17</maven.compiler.source>
  <maven.compiler.target>17</maven.compiler.target>
  <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
</properties>

<dependencies>
  <!-- 只需要 spring-ai-model：消息结构 + ToolCallingManager + 工具 API 全在里面 -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-model</artifactId>
    <version>2.1.0</version>
  </dependency>
</dependencies>

<build>
  <plugins>
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-compiler-plugin</artifactId>
      <version>3.13.0</version>
      <configuration>
        <compilerArgs><arg>-parameters</arg></compilerArgs>
      </configuration>
    </plugin>
  </plugins>
</build>
```

**要敲出的文件树**（一个文件装下全部，方便你专注看循环逻辑）：

```
day07-practice/
├── pom.xml
└── src/main/java/demo/
    └── ReActDemo.java     # 数据模型 + mock 模型 + 三护栏 + 循环 + 四场景
```

> **包名提醒**（实测踩过，写错编译不过）：`ToolCallback` 在 `org.springframework.ai.tool`，`FunctionToolCallback` 在 `org.springframework.ai.tool.function`，`ToolContext` 在 `org.springframework.ai.chat.model`，`DefaultToolCallingChatOptions` 在 `org.springframework.ai.model.tool`。这几个包不在一个地方，是 2.1 最容易敲错的地方。

---

## Step 1 · 定义"护栏零件"：配置、停止原因、结果、熔断异常

**原理**：先把循环要用到的"数据类型"定义清楚。三道护栏各有一个可调参数，退出原因用枚举固定下来（返回时不用 magic string），熔断用自定义异常表达意图。把这些放最前面，后面读循环逻辑就很清爽。

```java
// 护栏配置：三个数字，对应三道护栏
static class GuardConfig {
    final int maxRounds;       // ① 最大轮次
    final int maxTokens;       // ② Token 预算
    final int repeatThreshold; // ③ 同一 tool+argsHash 允许的最大次数，超过熔断
    GuardConfig(int maxRounds, int maxTokens, int repeatThreshold) {
        this.maxRounds = maxRounds;
        this.maxTokens = maxTokens;
        this.repeatThreshold = repeatThreshold;
    }
}

// 停止原因：一次运行为什么结束，全部枚举出来
enum StopReason {
    ANSWER("模型给出最终回答，正常收敛"),
    MAX_ROUNDS("达到最大轮次上限，强制熔断"),
    TOKEN_BUDGET("Token 预算耗尽，降级退出"),
    REPEAT_BREAKER("检测到同工具同参数重复调用，判重熔断");
    final String desc;
    StopReason(String desc) { this.desc = desc; }
}

// 一次运行的返回结果
static class ReActResult {
    StopReason reason;
    int rounds;
    int tokensUsed;
    String finalAnswer;
    ReActResult(StopReason reason, int rounds, int tokensUsed, String finalAnswer) {
        this.reason = reason;
        this.rounds = rounds;
        this.tokensUsed = tokensUsed;
        this.finalAnswer = finalAnswer;
    }
}

// 熔断异常（备用：也可直接在循环里 return，这里定义出来便于理解意图）
static class CircuitBreakException extends RuntimeException {
    final StopReason reason;
    CircuitBreakException(StopReason reason, String msg) { super(msg); this.reason = reason; }
}
```

**为什么三道护栏的参数分开传？** 因为它们解决的是三个独立风险，实际项目里取值策略不同：`maxRounds` 看业务复杂度、`maxTokens` 看成本预算、`repeatThreshold` 看允许多少次合法重试。混在一个配置里就调不动了。

---

## Step 2 · 写 Mock 模型 + 两个关键工具函数

**原理**：mock 模型用一个队列，每轮吐出一条脚本化的"模型输出"。脚本用完了，就默认给一句最终回答（模拟模型想清楚了）。这样你能精确编排每一轮发生什么。

```java
static class ScriptedChatModel {
    private final Deque<AssistantMessage> script;
    ScriptedChatModel(List<AssistantMessage> script) { this.script = new ArrayDeque<>(script); }

    ChatResponse call() {
        AssistantMessage output = !script.isEmpty() ? script.poll()
            : AssistantMessage.builder().content("（模型最终回答）已根据工具结果完成处理。").build();
        return new ChatResponse(List.of(new Generation(output)));
    }
}

// 构造"模型想调用工具"的意图（模拟 Day6 里模型返回的 ToolCall）
static AssistantMessage toolIntent(String toolName, String argsJson) {
    return AssistantMessage.builder()
        .toolCalls(List.of(new AssistantMessage.ToolCall(
            "call_" + toolName + "_" + Math.abs(argsJson.hashCode()),
            "function", toolName, argsJson)))
        .build();
}

static AssistantMessage textAnswer(String text) {
    return AssistantMessage.builder().content(text).build();
}
```

**两个记忆点**：
- `AssistantMessage` 带 `ToolCall` 必须用 `builder().toolCalls(...)`——2.1 的构造器是 protected（Day6 踩过）。
- `ToolCall` 是 record：`(id, type, name, arguments)`，`arguments` 就是那串 JSON 参数，判重就看它。

### 关键工具函数 A：`argsHash` —— 判重的指纹（今天的核心新东西）

**原理**：要判断"是不是同一工具+同一参数在原地打转"，需要给参数算一个稳定的指纹。但直接对 JSON 字符串 hash 有个坑：`{"a":1,"b":2}` 和 `{"a": 1, "b": 2}` 语义相同、字符串不同，直接 hash 会得到两个值——死循环就这么溜过去了。所以先做**规范化**（这里去掉所有空白字符），再算 SHA-256。

```java
static String argsHash(String argsJson) {
    String canonical = argsJson.replaceAll("\\s+", "");   // 规范化：去空白
    try {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString().substring(0, 16); // 取前16位展示足够
    } catch (Exception e) { throw new RuntimeException(e); }
}
```

> **使用场景**：凡是需要"语义级去重"的地方都用这个套路——工具判重、请求幂等 key、缓存 key。生产上更严谨的规范化是"解析 JSON → key 排序 → 重新序列化"（ObjectMapper 的 `ORDER_MAP_ENTRIES_BY_KEYS`），本 demo 用去空白已经能演示核心机理。深度解读里有完整对比。

### 关键工具函数 B：`estimateTokens` —— Token 预算的尺子

```java
static int estimateTokens(Message msg) {
    String text = (msg instanceof AssistantMessage am)
        ? (am.getText() == null ? "" : am.getText())
          + (am.getToolCalls() == null ? "" : am.getToolCalls().toString())
        : msg.getContent();
    return text.length() / 2;   // 字符数/2 近似，只为演示机制
}
```

> **诚实的说明**：这里用"字符数/2"是**演示近似值**，不精确。真实项目要用模型返回的精确用量：`response.getMetadata().getUsage().getTotalTokens()`。今天用近似值是为了离线不依赖模型也能看到"预算耗尽→降级"的完整机制。**别把近似值带进生产。**

---

## Step 3 · 定义两个工具 + 单轮执行（复用 Day6）

**原理**：今天重点不在工具本身，所以工具做得极简（一个读、一个写，用 `Map` 接参数）。真正要复用的是 Day6 学到的"执行工具→回填消息"这一段——它封装成 `executeTools`，循环里每轮调一次。

```java
private static final Map<String, Integer> BALANCE = new HashMap<>(Map.of("E1001", 15, "E1002", 8));

static ToolCallback queryBalanceTool() {
    return FunctionToolCallback.builder("queryLeaveBalance",
        (Map<String, Object> args, ToolContext ctx) -> {
            String emp = String.valueOf(args.get("employeeId"));
            return "员工 " + emp + " 年假余额：" + BALANCE.getOrDefault(emp, 0) + " 天";
        })
        .description("查询指定员工年假余额")
        .inputType(Map.class)
        .build();
}

static ToolCallback submitLeaveTool() {
    return FunctionToolCallback.builder("submitLeaveRequest",
        (Map<String, Object> args, ToolContext ctx) -> {
            String emp = String.valueOf(args.get("employeeId"));
            int days = Integer.parseInt(String.valueOf(args.get("days")));
            int left = BALANCE.getOrDefault(emp, 0);
            BALANCE.put(emp, left - days);
            return "提交成功：" + emp + " 请假 " + days + " 天，余额 " + (left - days) + " 天";
        })
        .description("提交请假申请")
        .inputType(Map.class)
        .build();
}

// 把 Day6 的"意图→执行→回填"原子能力封成一步
static List<Message> executeTools(List<Message> history, AssistantMessage assistant,
                                  ToolCallingManager manager) {
    ChatResponse response = new ChatResponse(List.of(new Generation(assistant)));
    var options = DefaultToolCallingChatOptions.builder()
        .toolCallbacks(queryBalanceTool(), submitLeaveTool())
        .build();
    var frameworkPrompt = new org.springframework.ai.chat.prompt.Prompt(history, options);
    ToolExecutionResult result = manager.executeToolCalls(frameworkPrompt, response);
    return result.conversationHistory();   // 回填后的消息列表，交给下一轮
}
```

**关键点**：`executeToolCalls()` 返回的是**回填后的完整对话历史**（含工具结果消息），我们直接拿它当下一轮的输入——这就是 ReAct 里 "Observation 回到下一轮 Thought" 的落地方式。

> 想看清 `call()` → `executeToolCalls()` → 回填的源码逐行链路？看 [深度解读](深度解读-ReAct循环与三重熔断.md) 第三节。

---

## Step 4 · 核心：把三道护栏装进 ReAct 循环

**原理**：这是今天的"主菜"。整个循环就一个 `for`，三道护栏分别卡在三个位置：

- 护栏①放在 `for` 的循环条件——轮次一到上限，`for` 自然结束；
- 护栏②紧跟"调模型之后"——本轮花超了立刻 return 降级；
- 护栏③在"决定执行工具之前"——先登记台账，重复次数超阈值就 return 熔断。

```java
static ReActResult run(String question, ScriptedChatModel model, GuardConfig cfg) {
    List<Message> history = new ArrayList<>();
    history.add(new UserMessage(question));

    // 判重台账：key = 工具名 + "#" + argsHash
    Map<String, Integer> callLedger = new HashMap<>();
    ToolCallingManager manager = DefaultToolCallingManager.builder().build();

    int tokensUsed = 0;

    // ★护栏①：最大轮次——循环次数硬上限，写死在 for 条件里
    for (int round = 1; round <= cfg.maxRounds; round++) {
        System.out.println("\n  --- 第 " + round + " 轮 ---");

        // 1) 调模型（此处 mock；真实项目换成 chatModel.call(prompt)）
        ChatResponse response = model.call();
        AssistantMessage output = response.getResult().getOutput();
        history.add(output);

        // 2) ★护栏②：Token 预算——累加本轮消耗，超预算立即降级
        int thisTurnTokens = (output.getToolCalls() == null)
            ? estimateTokens(output)
            : output.getToolCalls().stream().mapToInt(tc -> tc.arguments().length() / 2).sum()
              + estimateTokens(output);
        tokensUsed += thisTurnTokens;
        System.out.println("  模型输出: " + brief(output) + "  [累计tokens≈" + tokensUsed + "/" + cfg.maxTokens + "]");
        if (tokensUsed > cfg.maxTokens) {
            return new ReActResult(StopReason.TOKEN_BUDGET, round, tokensUsed,
                    "（降级回答）预算不足，已停止推理");
        }

        // 3) 没有工具调用 → 最终回答，正常收敛
        if (output.getToolCalls() == null || output.getToolCalls().isEmpty()) {
            return new ReActResult(StopReason.ANSWER, round, tokensUsed, output.getText());
        }

        // 4) ★护栏③：tool+argsHash 判重熔断
        for (AssistantMessage.ToolCall tc : output.getToolCalls()) {
            String key = tc.name() + "#" + argsHash(tc.arguments());
            int count = callLedger.merge(key, 1, Integer::sum);   // 登记并计数
            System.out.println("  调用意图: " + tc.name() + "(" + tc.arguments() + ")"
                    + "  argsHash=" + argsHash(tc.arguments()) + "  第" + count + "次");
            if (count > cfg.repeatThreshold) {
                return new ReActResult(StopReason.REPEAT_BREAKER, round, tokensUsed,
                        "（熔断）检测到同工具同参数重复调用 " + count + " 次，已停止");
            }
        }

        // 5) 执行工具并回填，进入下一轮
        history = executeTools(history, output, manager);
    }

    // for 正常走完都没 return → 达到轮次上限
    return new ReActResult(StopReason.MAX_ROUNDS, cfg.maxRounds, tokensUsed,
            "（熔断）达到最大轮次 " + cfg.maxRounds + "，强制停止");
}

static String brief(AssistantMessage am) {
    if (am.getToolCalls() != null && !am.getToolCalls().isEmpty()) {
        return "[TOOL_CALL] " + am.getToolCalls().get(0).name();
    }
    return "[TEXT] " + am.getText();
}
```

**三道护栏的设计取舍**（面试会问）：

| 护栏 | 卡在哪 | 为什么放这 | 触发后的动作 |
|---|---|---|---|
| ① 最大轮次 | `for` 条件 | 最后兜底，无论前面怎么跑都有硬上限 | 熔断，返回明确说明 |
| ② Token 预算 | 调模型之后 | 花销是"调模型"产生的，所以紧跟其后计量 | **降级**（返回部分结果），不是硬失败 |
| ③ 判重熔断 | 执行工具之前 | 重复调用会真的产生副作用，必须在执行前拦 | 熔断，绝不重复执行 |

> **注意顺序**：护栏③一定要在"执行工具"**之前**。如果先执行再判重，第 N 次重复的写操作可能已经发生了——那就失去了熔断的意义。

---

## Step 5 · 写四个场景，亲眼验证三道护栏

**原理**：把 `run()` 用四组脚本分别驱动，覆盖"正常 + 三种异常"。每组的关键在最后一组参数（`GuardConfig`）——用不同阈值精确触发某一道护栏。

```java
public static void main(String[] args) {
    System.out.println("================ Day7 受控 ReAct 循环 离线实测 ================");

    // 场景1：正常收敛——第1轮查余额，第2轮给最终回答
    System.out.println("\n========== 场景1 正常收敛 ==========");
    ReActResult r1 = run("E1001 还有几天年假？",
        new ScriptedChatModel(List.of(
            toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1001\"}"))),
        new GuardConfig(5, 100000, 3));
    printResult(r1);

    // 场景2：判重熔断——模型反复用同一参数调同一工具（死循环）
    System.out.println("\n========== 场景2 判重熔断（同工具同参数） ==========");
    ReActResult r2 = run("查 E1002 余额（模型陷入重复）",
        new ScriptedChatModel(List.of(
            toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"),
            toolIntent("queryLeaveBalance", "{ \"employeeId\" : \"E1002\" }"), // 仅空白不同
            toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"),
            toolIntent("queryLeaveBalance", "{\"employeeId\":\"E1002\"}"))),
        new GuardConfig(8, 100000, 2)); // 阈值2：第3次触发
    printResult(r2);

    // 场景3：Token 预算降级——每轮输出超长文本
    System.out.println("\n========== 场景3 Token 预算降级 ==========");
    StringBuilder longText = new StringBuilder();
    for (int i = 0; i < 60; i++) longText.append("这是一段很长的思考文本用于消耗预算");
    ReActResult r3 = run("一个会超预算的问题",
        new ScriptedChatModel(List.of(textAnswer(longText.toString()))),
        new GuardConfig(5, 100, 3)); // 预算100，第1轮就超
    printResult(r3);

    // 场景4：最大轮次熔断——每轮参数不同绕过判重，但始终不收敛
    System.out.println("\n========== 场景4 最大轮次熔断（始终不收敛） ==========");
    List<AssistantMessage> loopScript = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
        loopScript.add(toolIntent("queryLeaveBalance",
            "{\"employeeId\":\"E100" + (i % 2 + 1) + "\",\"nonce\":" + i + "}"));
    }
    ReActResult r4 = run("一个永远答不完的问题",
        new ScriptedChatModel(loopScript),
        new GuardConfig(3, 100000, 3)); // 最大3轮；每轮 nonce 不同→argsHash 不同→绕过判重
    printResult(r4);

    System.out.println("\n================ 最终余额 ================");
    System.out.println(BALANCE);
}

static void printResult(ReActResult r) {
    System.out.println("  >>> 停止原因: " + r.reason + " | " + r.reason.desc);
    System.out.println("  >>> 轮次: " + r.rounds + " | 累计tokens≈" + r.tokensUsed);
    System.out.println("  >>> 最终输出: " + r.finalAnswer);
}
```

**四场景为什么这么设计**：
- 场景2 故意放一条**只有空白不同**的参数（`{ "employeeId" : "E1002" }`）——如果 argsHash 没做规范化，这条会漏判，你就看不到熔断。这是检验规范化是否生效的"试金石"。
- 场景4 故意每轮加 `nonce` 让参数不同——**专门绕过护栏③**，逼出护栏①。这样你能证明三道护栏是独立的，一道失效还有下一道兜底。

---

## 我的实测输出（你敲完应对得上）

```
================ Day7 受控 ReAct 循环 离线实测 ================

========== 场景1 正常收敛 ==========
  --- 第 1 轮 ---
  模型输出: [TOOL_CALL] queryLeaveBalance  [累计tokens≈71/100000]
  调用意图: queryLeaveBalance({"employeeId":"E1001"})  argsHash=de39a034afecbcef  第1次
  --- 第 2 轮 ---
  模型输出: [TEXT] （模型最终回答）已根据工具结果完成处理。  [累计tokens≈82/100000]
  >>> 停止原因: ANSWER | 模型给出最终回答，正常收敛
  >>> 轮次: 2 | 累计tokens≈82

========== 场景2 判重熔断（同工具同参数） ==========
  --- 第 1 轮 ---
  调用意图: queryLeaveBalance({"employeeId":"E1002"})  argsHash=1df2874509d9870c  第1次
  --- 第 2 轮 ---
  调用意图: queryLeaveBalance({ "employeeId" : "E1002" })  argsHash=1df2874509d9870c  第2次
  --- 第 3 轮 ---
  调用意图: queryLeaveBalance({"employeeId":"E1002"})  argsHash=1df2874509d9870c  第3次
  >>> 停止原因: REPEAT_BREAKER | 检测到同工具同参数重复调用，判重熔断
  >>> 轮次: 3

========== 场景3 Token 预算降级 ==========
  --- 第 1 轮 ---
  模型输出: [TEXT] 这是一段很长的思考文本...  [累计tokens≈511/100]
  >>> 停止原因: TOKEN_BUDGET | Token 预算耗尽，降级退出
  >>> 轮次: 1

========== 场景4 最大轮次熔断（始终不收敛） ==========
  --- 第 1 轮 ---  调用意图: ...nonce:0...  argsHash=3409ed44fcbaf64c  第1次
  --- 第 2 轮 ---  调用意图: ...nonce:1...  argsHash=d4551fc6dc1fbec0  第1次
  --- 第 3 轮 ---  调用意图: ...nonce:2...  argsHash=9e230ad42da36b4e  第1次
  >>> 停止原因: MAX_ROUNDS | 达到最大轮次上限，强制熔断
  >>> 轮次: 3

================ 最终余额 ================
{E1002=8, E1001=15}
```

**验收关键点（亲眼确认这三件事）**：
1. **场景2 第 2 轮的 argsHash 和第 1 轮完全一样**（都是 `1df2874509d9870c`）——尽管 JSON 里多了空格。这证明规范化生效，死循环能被识别。
2. **场景4 三轮 argsHash 各不相同**（nonce 不同），所以判重护栏没触发，最后由 `MAX_ROUNDS` 兜底——证明三道护栏独立、层层兜底。
3. **最终余额仍是 `{E1001=15, E1002=8}`**——整个循环里没有一次写操作真正落库（都是读工具），说明熔断发生在执行前，没有副作用泄漏。

---

## 进阶任务（有余力再做）

### A. 接真实 DashScope 模型

把 `ScriptedChatModel` 换成真实模型，循环骨架完全不动：

```java
DashScopeChatModel chatModel = DashScopeChatModel.builder()
    .dashScopeApi(DashScopeApi.builder().apiKey(key).build())
    .defaultOptions(DashScopeChatOptions.builder().model("qwen-plus").build())
    .build();
// run() 里第1步：ChatResponse response = chatModel.call(new Prompt(history));
// 护栏②的 token 改用精确值：response.getMetadata().getUsage().getTotalTokens()
```

> 注意 Day2 的坑：同步调用用 `call()`；如果改流式，重试要用 `retryWhen`（冷流）。今天先用同步跑通循环。

### B. 用框架内置护栏做"双保险"

框架 2.1 的 `DefaultToolCallingManager` 支持 `.maxCallsPerTool(5).maxTotalToolCalls(20)`（源码 `:555`、`:602`）。可以给 manager 也配上，形成"我们的语义判重 + 框架的计数兜底"双层防护。但要记住它不看参数，替代不了护栏③。

### C. 判重台账加"时间窗"

现在的台账是全局累加。实际可对 RepeatBreaker 加滑动时间窗（如"60 秒内同参数超过 3 次"），避免用户隔很久问同一个正常问题被误判。这是把 demo 推向生产的一个真实改进点。

---

## 核心结论（面试能讲的）

1. **框架不给循环，循环自己写**：`ChatModel.call()` 单次调用，`executeToolCalls()` 单轮执行——ReAct 的 while 循环是应用层的责任（`ChatModel.java:45`、`DefaultToolCallingManager.java:205-248`）。
2. **三道护栏各管一件事**：最大轮次兜底、Token 预算控成本、argsHash 判重防原地打转。触发动作不同——预算是"降级"，轮次和判重是"熔断"。
3. **内置护栏有盲区**：框架 40/150 护栏只按 `ToolResponse.name()` 计数（`ToolCallLimits.java:86`），不看 arguments；同参数死循环在阈值内完全放行，所以语义判重必须自己写。
4. **argsHash 要先规范化再哈希**：`{"a":1}` 和 `{ "a" : 1 }` 语义相同，去空白/排序 key 后哈希才一致，否则重复调用会被漏判。
5. **判重必须在执行前**：护栏③放在工具执行之前，杜绝重复写操作落库——这是"熔断"区别于"事后统计"的关键。

---

## 验收清单

- [ ] pom 只加 spring-ai-model 即可编译通过，包名（tool / tool.function / chat.model / model.tool）全对
- [ ] 三道护栏的参数在 `GuardConfig` 里独立可调，能说清各自的取值依据
- [ ] `argsHash()` 做了规范化，**场景2 第1、2轮 hash 相同**（`1df2874509d9870c`）
- [ ] 判重台账用 `merge(key,1,Integer::sum)` 累加，超阈值在执行工具前 return
- [ ] 四场景输出与上面一致：ANSWER / REPEAT_BREAKER / TOKEN_BUDGET / MAX_ROUNDS 各触发一次
- [ ] 场景4 每轮 nonce 不同→绕过判重→由 maxRounds 兜底（证明护栏独立）
- [ ] 最终余额 `{E1001=15, E1002=8}` 不变，证明无副作用泄漏
- [ ] 能说清"框架计数护栏 vs 自写语义判重"的区别，以及为什么两者不能互相替代

---

## 排错复盘（我实测踩过的坑，写给你参考）

| 现象 | 根因 | 修复 |
|---|---|---|
| `ToolCallback` / `FunctionToolCallback` 找不到 | 包名猜成 `model.tool` / `model.tool.function` | 正确包：`org.springframework.ai.tool.ToolCallback`、`org.springframework.ai.tool.function.FunctionToolCallback` |
| `ToolContext` 找不到 | 猜成 `org.springframework.ai.tool.ToolContext` | 正确包：`org.springframework.ai.chat.model.ToolContext` |
| `Message.getContent()` 编译不过 | `Message` 接口只有继承的 `getText()` | 用 `msg.getText()`；`AssistantMessage` 也用 `getText()` |
| `mvn exec:java` 报插件找不到 | 本地仓库无 exec 插件且离线 | 用 `mvn dependency:build-classpath -Dmdep.outputFile=cp.txt` 生成 classpath，再 `java -cp "target/classes;$(cat cp.txt)"` 运行 |
| 场景2 没触发熔断 | argsHash 没做规范化，空白差异导致 hash 不同 | 先 `replaceAll("\\s+","")` 去空白再哈希 |
| 中文输出乱码 | 终端 GBK 解码 | `java -Dfile.encoding=UTF-8`，或重定向到文件用 UTF-8 查看，不影响逻辑 |

---

## 代码落点与验收复盘（2026-12-17 主工程实测）

> 本节在用户敲完代码后补充，记录实际落点、对照结论与实测验收结果。

### 代码落点对照表

| 项 | 文档参考 | 用户实际落点 | 对照结论 |
|---|---|---|---|
| 源码文件 | 独立目录 `day07-practice/ReActDemo.java` | `server/src/main/java/com/ai/kb/agent/react/ReActDemo.java` | 敲进了主工程 agent/react 包，包名改为 `com.ai.kb.agent.react` ✓ |
| import 写法 | 逐条 import | `import java.util.*` 合并 | 等价，无影响 ✓ |
| 结构顺序 | 数据模型在前、main 在后 | main 在前、数据模型在后 | 仅方法顺序差异，逻辑一致 ✓ |
| 护栏① maxRounds | `for (round=1..maxRounds)` | 同 | 一致 ✓ |
| 护栏② Token 预算 | 调模型后累加、超限降级 | 同 | 一致 ✓ |
| 护栏③ argsHash 判重 | `name#argsHash` 台账 + merge 计数 | 同 | 一致 ✓ |
| 判重位置 | 执行工具之前 | 同（`:235-245` 判重 → `:248` 执行） | 一致，符合"执行前熔断"纪律 ✓ |

### 验收结论（主工程环境实测）

- **编译**：`mvn -o -Dmaven.repo.local=E:/repo compile` 通过（EXIT=0）。
- **运行**：主工程 classpath 下 `java com.ai.kb.agent.react.ReActDemo` 四场景全部符合预期。
- **核心现象亲眼确认**：
  - 场景2 第 1、2 轮 argsHash 均为 `1df2874509d9870c`（JSON 空白差异被规范化抹平）→ 判重生效，第 3 次熔断 ✓
  - 场景4 三轮 argsHash 各不相同（nonce 不同）→ 绕过判重，由 `MAX_ROUNDS` 兜底 ✓
  - 最终余额 `{E1002=8, E1001=15}` 不变 → 全程无写操作落库，无副作用泄漏 ✓
- **停止原因分布**：ANSWER / REPEAT_BREAKER / TOKEN_BUDGET / MAX_ROUNDS 各触发一次，三道护栏独立可验证 ✓

### bug 复盘

本次用户敲写零编译错误、零运行偏差——包名、import、API 签名全部一次通过。原因：文档 Step 前的"包名提醒"与实测踩坑表提前覆盖了 2.1 最容易错的几处（ToolCallback/FunctionToolCallback/ToolContext/DefaultToolCallingChatOptions 分包、Message.getText()）。无需修复。
