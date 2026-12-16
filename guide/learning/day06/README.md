# Day 6 · Tool Calling：意图 → 强校验 → 执行 → 回填

> 学习路线：第 2 周 · Agent 最小闭环 + 工程化映射 的第 1 天
> 任务原文：`F:/WorkBuddy/转型-Agent方向/AI 应用开发.md`
> - Day 6：`Tool Calling：模型输出调用意图 → Java 端 Bean Validation 强校验 → 执行 → 结果回填`（产出：**2 个工具，1 读 1 写**）**优先级 [必]**
> 前置：Day1~Day5（尤其 Day3 结构化 Prompt、Day5 检索）。今天是第 2 周 Agent 闭环的起点。
> 状态：**离线实测编译通过 + 四场景运行验证**（2026-12-16，mock 模型输出，不依赖 Key/网络）

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| README.md（本文） | 一步步敲出 2 个工具 + Bean Validation 校验 + ToolCallingManager 执行回填，跑通四场景 | 动手主线 |
| [深度解读-ToolCalling与强校验.md](深度解读-ToolCalling与强校验.md) | 工具执行源码链路 + 协议层校验 vs 业务层校验分层 + Bean Validation 机理 + @Tool/@ToolParam 参数映射 | 原理深挖 |

> **每日文档规范**：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

> **⚠️ 学习方式说明（重要）**：这份文档是给你**亲手敲**的。请在自己的独立目录敲代码（建议 `F:/WorkBuddy/day06-practice/` 或你在 `server/` 下新建的包），我**不会**把代码写进主工程。每一步都先讲原理再给代码，你敲完、反馈、验收通过，再进入下一步。提交也必须由你明确说"提交"我才做。

---

## 今天要拿到什么

1. **一条完整的工具调用链路**：模型（这里先 mock）输出"我要调用某个工具 + 参数" → Java 端**强校验参数** → 真正执行工具 → 把结果**回填**成消息再交给模型。这是所有 Agent 的原子能力，Day7 的 ReAct 循环就是把它套进 while 里。
2. **一道安全防线**：LLM 输出的参数**不可信**——它可能给负数天数、超长文本、格式错误。用 `jakarta.validation` 注解声明规则，执行前校验，非法意图直接拦下、回填错误，**绝不执行写操作**。
3. **两种工具定义方式**：编程式 `FunctionToolCallback`（今天主用，控制力强）+ 注解式 `@Tool` / `@ToolParam`（企业常用，附在进阶）。

> 今天全程**不调用真实 LLM**：模型输出的"调用意图"用手工构造的 `AssistantMessage.ToolCall` 模拟（真实场景由 DashScope 返回，机制完全一样）。这样能专注把"校验 + 执行 + 回填"三段的机理看清，不被 Key/网络干扰。

---

## 核心概念：四段链路与两层校验（先看图再动手）

一次工具调用分四段：

```
① 意图     模型输出 ToolCall{name, arguments(JSON)}   ← 今天用 mock 模拟
   ↓
② 强校验   Java 端 Bean Validation 校验 arguments 反序列化出的 DTO  ★ 今天重点
   ↓  （非法 → 直接回填错误，不进入 ③）
③ 执行     合法才真正调用工具函数（读余额 / 写请假）
   ↓
④ 回填     结果包装成 ToolResponseMessage，交回模型继续推理
```

**关键认知——校验分两层，别混为一谈**（这是今天最容易讲错的地方）：

| 层 | 谁负责 | 校验什么 | 对应类 |
|---|---|---|---|
| 协议层 | 框架（Alibaba 扩展） | ToolCall 结构完整？function/name 非空？LENGTH 截断时 JSON 是否完整？ | `DefaultToolCallValidator`（`ToolCallValidator.java` 实现，源码 :43-108） |
| **业务层** | **我们自己写** | 参数**值**合法吗？days≥1、employeeId 格式、reason 长度…… | `jakarta.validation.Validator` + DTO 注解 |

Spring AI 2.1 **没有内置 Bean Validation**（jar 里搜不到 validation 类）。框架那层 `ToolCallValidator` 只防"JSON 截断/结构损坏"，**完全不校验参数值**——所以业务校验必须我们在工具函数入口自己做。这就是为什么路线把"Java 端 Bean Validation 强校验"单列为必须掌握的一步。

---

## 前置检查 / 目录结构

```bash
java -version        # JDK17
```

**新建独立 Maven 工程**（建议放 `F:/WorkBuddy/day06-practice/`，不碰主工程），`pom.xml` 要新增的依赖：Spring AI model（ToolCallback/ToolCallingManager）+ Bean Validation 三件套：

```xml
<properties>
  <maven.compiler.source>17</maven.compiler.source>
  <maven.compiler.target>17</maven.compiler.target>
  <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  <spring-ai.version>2.1.0</spring-ai.version>
</properties>

<dependencies>
  <!-- 工具调用核心 API：ToolCallback / ToolCallingManager / 消息结构 -->
  <dependency>
    <groupId>org.springframework.ai</groupId>
    <artifactId>spring-ai-model</artifactId>
    <version>${spring-ai.version}</version>
  </dependency>
  <!-- Bean Validation：API + Hibernate 实现 + EL（消息插值用） -->
  <dependency>
    <groupId>jakarta.validation</groupId>
    <artifactId>jakarta.validation-api</artifactId>
    <version>3.1.1</version>
  </dependency>
  <dependency>
    <groupId>org.hibernate.validator</groupId>
    <artifactId>hibernate-validator</artifactId>
    <version>9.1.6.Final</version>
  </dependency>
  <dependency>
    <groupId>org.glassfish.expressly</groupId>
    <artifactId>expressly</artifactId>
    <version>6.0.0</version>
  </dependency>
</dependencies>
```

> **依赖关系说明**：`spring-ai-model` 传递引入 `tools.jackson`（Jackson 3），`FunctionToolCallback` 用它把 arguments JSON 反序列化成我们的 DTO。`expressly` 是 Hibernate Validator 的 EL 实现（校验消息里 `{max}` 这类插值要用），缺了启动会报 `NoClassDefFoundError: jakarta/el/ExpressionFactory`。

要敲出的文件树：

```
day06-practice/
├── pom.xml
└── src/main/java/demo/
    └── ToolCallingDemo.java     # 一个文件装下全部（DTO + 工具 + 主流程）
```

---

## Step 1 · 定义两个工具的入参 DTO，用注解声明"合法意图"的边界

**原理**：工具调用的第一道防线是"参数长什么样才合法"。与其在代码里写一堆 `if (days < 1) throw...`，不如把规则**声明式**写在 DTO 字段上——`jakarta.validation` 的注解就是规则，`Validator` 统一执行。好处：规则集中、可复用、错误信息标准化。

先敲两个 DTO（读工具入参 `LeaveBalanceQuery`、写工具入参 `LeaveRequest`）：

```java
import jakarta.validation.constraints.*;

// —— 读工具入参：查年假余额 ——
public static class LeaveBalanceQuery {
    @NotBlank(message = "employeeId 不能为空")
    @Pattern(regexp = "E\\d{4}", message = "employeeId 格式应为 E + 4位数字，如 E1001")
    private String employeeId;
    // getter / setter
}

// —— 写工具入参：提交请假 ——
public static class LeaveRequest {
    @NotBlank(message = "employeeId 不能为空")
    @Pattern(regexp = "E\\d{4}", message = "employeeId 格式应为 E + 4位数字")
    private String employeeId;

    @NotNull(message = "days 不能为空")
    @Min(value = 1, message = "days 至少为 1 天")
    @Max(value = 20, message = "days 不能超过 20 天")
    private Integer days;

    @NotBlank(message = "reason 不能为空")
    @Size(max = 100, message = "reason 不能超过 100 字")
    private String reason;
    // getter / setter
}
```

**注解机理**（常用的几个，面试会问）：

| 注解 | 约束 | 用在这里的原因 |
|---|---|---|
| `@NotBlank` | 非 null 且 trim 后非空 | 员工号/事由不能空，挡住 `""` 和 `"  "` |
| `@Pattern` | 正则匹配 | 员工号必须 `E1001` 这种格式，挡住乱填 |
| `@Min/@Max` | 数值范围 | 请假天数 1~20，挡住负数（我们的核心演示） |
| `@Size` | 字符串/集合长度 | 事由不超过 100 字，防超长输入 |
| `@NotNull` | 非 null | 与 `@NotBlank` 区别：`@NotNull` 只挡 null，空串放行 |

> **踩坑提醒**：`@NotBlank` 只能用在 `String` 上；数值类型用 `@NotNull` + `@Min/@Max`。别把 `@NotBlank` 贴到 `Integer days` 上——运行时会抛 `UnexpectedTypeException`。

---

## Step 2 · 写"校验闸门"：执行前统一校验，失败抛异常

**原理**：把校验收敛到一个方法 `validate(validator, obj)`，任何工具执行前都先过这道闸门。违反约束就抛异常——这个异常会被框架捕获并**回填给模型**（不是让应用崩溃），模型看到错误可以自我纠正重试。

```java
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;

private static <T> void validate(Validator validator, T obj) {
    Set<ConstraintViolation<T>> violations = validator.validate(obj);
    if (!violations.isEmpty()) {
        String msg = violations.stream()
            .map(v -> v.getPropertyPath() + " " + v.getMessage())
            .collect(Collectors.joining("; "));
        throw new ToolValidationException("参数校验失败: " + msg);
    }
}

public static class ToolValidationException extends RuntimeException {
    public ToolValidationException(String msg) { super(msg); }
}
```

**为什么抛普通 RuntimeException 也行？** 因为 `FunctionToolCallback.callMethod()`（源码 `:118-127`）会把所有非 `ToolExecutionException` 的异常包装成 `ToolExecutionException`，再由 `DefaultToolCallingManager`（源码 `:405-407`）转成一条**错误回填消息**。所以你自定义的校验异常会被优雅地送回模型，而不是中断整个流程——这条链路我们会在深度解读里逐行看。

> 初始化 Validator：`ValidatorFactory factory = Validation.buildDefaultValidatorFactory(); Validator validator = factory.getValidator();` 程序结束记得 `factory.close()`。

---

## Step 3 · 定义两个工具（1 读 1 写），在入口挂上校验闸门

**原理**：用 `FunctionToolCallback.builder(name, function)` 把普通 Java 函数包装成框架能调用的"工具"。三个关键设置：工具名（模型按这个名字调用）、description（模型据此决定是否调用、怎么填参数）、inputType（参数 DTO 类型，框架据此反序列化 JSON）。

先准备模拟数据（一个内存 Map 当年假余额表）：

```java
private static final Map<String, Integer> BALANCE = new java.util.HashMap<>(Map.of(
    "E1001", 15, "E1002", 8
));
```

工具1——**读**（查询余额，无副作用）：

```java
ToolCallback queryBalanceTool = FunctionToolCallback
    .builder("queryLeaveBalance", (LeaveBalanceQuery q, ToolContext ctx) -> {
        validate(validator, q);                          // ★ 执行前强校验
        int left = BALANCE.getOrDefault(q.getEmployeeId(), 0);
        return "员工 " + q.getEmployeeId() + " 年假余额：" + left + " 天";
    })
    .description("查询指定员工的剩余年假天数。入参 employeeId 形如 E1001。")
    .inputType(LeaveBalanceQuery.class)
    .build();
```

工具2——**写**（提交请假，会扣减余额）：

```java
ToolCallback submitLeaveTool = FunctionToolCallback
    .builder("submitLeaveRequest", (LeaveRequest r, ToolContext ctx) -> {
        validate(validator, r);                          // ★ 执行前强校验
        int left = BALANCE.getOrDefault(r.getEmployeeId(), 0);
        if (r.getDays() > left) {
            throw new ToolValidationException("余额不足：" + r.getEmployeeId()
                + " 仅剩 " + left + " 天，申请 " + r.getDays() + " 天");
        }
        BALANCE.put(r.getEmployeeId(), left - r.getDays());  // 真正写操作
        return "请假申请已提交：" + r.getEmployeeId() + " 请假 " + r.getDays()
            + " 天，事由=" + r.getReason() + "，剩余年假 " + BALANCE.get(r.getEmployeeId()) + " 天";
    })
    .description("提交年假申请。入参 employeeId/days/reason，days 1~20。")
    .inputType(LeaveRequest.class)
    .build();
```

**两层校验在这里的分工**（回扣前面的概念）：
- `validate(validator, r)` 是**业务层**：挡住 days=-5、reason 超长这类"参数非法"。
- `if (r.getDays() > left)` 是**业务规则层**：参数本身合法（比如 days=100 在 1~20 之间？不，100 会被 @Max 挡住；换成 days=18 但余额只有 8 就是这类）——参数合法但**业务上不允许**。两类都要挡，位置都在写操作 `BALANCE.put(...)` **之前**。

> **核心工程原则**：所有校验必须在**写操作之前**。今天的场景4就是这样——days=100 被 `@Max(20)` 挡下，`BALANCE` 纹丝不动。这就是"强校验"的意义：宁可回填错误，绝不让脏数据落库。

---

## Step 4 · 模拟"模型输出意图"，走真实 ToolCallingManager 链路

**原理**：真实场景里，DashScope 返回的 `ChatResponse` 里会带 `AssistantMessage.ToolCall{id, type, name, arguments}`。这里我们**手工构造**一个同样的结构来模拟，然后把它交给框架真实的 `ToolCallingManager.executeToolCalls()`——后面的"解析意图 → 找工具 → 执行 → 回填"全是框架真实代码，没有 mock。

```java
// 手工构造“模型输出的 ToolCall 意图”（真实场景由 LLM 返回）
AssistantMessage toolCallMsg = AssistantMessage.builder()
    .content("")
    .toolCalls(List.of(new AssistantMessage.ToolCall(
        "call_1", "function", "submitLeaveRequest",
        "{\"employeeId\":\"E1001\",\"days\":3,\"reason\":\"家中有事\"}")))
    .build();
ChatResponse response = new ChatResponse(List.of(new Generation(toolCallMsg)));

// Prompt 携带工具定义，ToolCallingManager 从这里拿到工具列表
Prompt prompt = Prompt.builder()
    .messages(List.<Message>of(new UserMessage("帮我处理请假")))
    .chatOptions(DefaultToolCallingChatOptions.builder()
        .toolCallbacks(tools)     // tools = { queryBalanceTool, submitLeaveTool }
        .build())
    .build();

// 执行：框架完成 找工具→反序列化→调用→回填
ToolCallingManager manager = DefaultToolCallingManager.builder().build();
ToolExecutionResult result = manager.executeToolCalls(prompt, response);

// 从回填后的会话历史取最后一条 ToolResponseMessage
Message last = result.conversationHistory().get(result.conversationHistory().size() - 1);
if (last instanceof ToolResponseMessage trm) {
    for (ToolResponseMessage.ToolResponse tr : trm.getResponses()) {
        System.out.println("回填结果: " + tr.responseData());
    }
}
```

**关键 API 的 file:line**（已用 sources.jar 核验）：
- 工具从 `Prompt.getOptions()` 取：`DefaultToolCallingManager.java:275-280`
- 从响应找 ToolCall：`:220-223`
- 调用工具：`:403`，异常转回填：`:405-407`
- 结果包装成 ToolResponse：`:412-413`

> **2.1 版本变化提醒**：`AssistantMessage` 的构造器是 protected，带 ToolCall 必须用 `builder().toolCalls(...)`（源码 `:167`、`:344`）。网上老教程的 `new AssistantMessage(content, toolCalls)` 在 2.1 编译不过。

---

## Step 5 · 跑四场景，亲眼验证"非法意图被拦、写操作没发生"

把 Step 4 的调用封装成一个 `run(...)` 方法，依次喂四组意图：

| 场景 | 意图 | 预期 |
|---|---|---|
| 1 合法读 | `queryLeaveBalance({"employeeId":"E1001"})` | 回填余额 15 天 |
| 2 合法写 | `submitLeaveRequest(... days:3 ...)` | 提交成功，15→12 天 |
| 3 参数非法 | `submitLeaveRequest(... days:-5 ...)` | 被 `@Min(1)` 拦截，**余额不变** |
| 4 业务规则 | `submitLeaveRequest(... days:100 ...)` | 被 `@Max(20)` 拦截，**余额不变** |

**我的实测输出**（你敲完应对得上）：

```
================ Day6 Tool Calling 全链路 ================

---------- 场景1 合法读：查询 E1001 年假余额 ----------
模型输出意图: queryLeaveBalance({"employeeId":"E1001"})
回填结果: "员工 E1001 年假余额：15 天"

---------- 场景2 合法写：E1001 请 3 天假 ----------
模型输出意图: submitLeaveRequest({"employeeId":"E1001","days":3,"reason":"家中有事"})
回填结果: "请假申请已提交：E1001 请假 3 天，事由=家中有事，剩余年假 12 天"

---------- 场景3 非法参数：days=-5 应被校验拦截 ----------
模型输出意图: submitLeaveRequest({"employeeId":"E1001","days":-5,"reason":"测试"})
回填结果: 参数校验失败: days days 至少为 1 天

---------- 场景4 业务规则：E1002 请 100 天 ----------
模型输出意图: submitLeaveRequest({"employeeId":"E1002","days":100,"reason":"长假"})
回填结果: 参数校验失败: days days 不能超过 20 天

================ 最终余额（验证写操作真实发生） ================
{E1002=8, E1001=12}
```

**验收关键点**：最后 `{E1001=12}` 而不是 `{E1001=4}` 或其他值——证明场景3/4 的非法调用**真的没有执行写操作**。这是今天最值得亲眼确认的现象：**LLM 给了坏参数，系统只是回填一句错误，数据毫发无损**。

> **小瑕疵说明**：场景3/4 的回填文本里 "days days 至少为 1 天" 出现了两次 days（一次是 propertyPath，一次是 message 里我写的字段名）。这是 demo 里 message 措辞的问题，不影响校验逻辑——你可以把自己 DTO 的 message 写成"至少为 1 天"（不带字段名）让输出更干净。

---

## 进阶任务（有余力再做）

### A. 注解式工具 `@Tool` / `@ToolParam`

除了编程式 `FunctionToolCallback`，企业里更常用注解式——在普通类的方法上贴 `@Tool`，用 `MethodToolCallbackProvider` 批量收集：

```java
public static class Tools {
    @Tool(description = "查询天气")
    public String weather(@ToolParam(description = "城市名") String city) {
        return city + " 晴 25度";
    }
}
ToolCallback[] cbs = MethodToolCallbackProvider.builder()
    .toolObjects(new Tools()).build().getToolCallbacks();
```

**必须踩过的坑**：`@Tool` 单参数方法若不标 `@ToolParam`，且 `javac` 没加 `-parameters`，参数名会丢——调用时得到 `"null 晴"`（实测）。两个解法二选一：① 参数标 `@ToolParam`；② Maven 编译插件加 `<parameters>true</parameters>`。两者都做最稳。加上后会生成带 `description`、`required` 的 JSON Schema，模型能正确填参。

### B. 接真实 DashScope（Day7 会做，今天先知道路径）

把 mock 的 `ChatResponse` 换成真实调用：

```java
DashScopeChatModel chatModel = DashScopeChatModel.builder()
    .dashScopeApi(DashScopeApi.builder().apiKey(key).build())
    .defaultOptions(DashScopeChatOptions.builder().model("qwen-plus").build())
    .toolCallingManager(manager)
    .build();
ChatResponse response = chatModel.call(prompt);   // 模型自己决定是否输出 ToolCall
```

框架会自动把 tool definition 发给模型、拿到意图后执行、回填、再让模型生成最终回答——这一段循环 Day7 展开。今天先把"校验 + 执行 + 回填"这三段吃透。

---

## 核心结论（面试能讲的）

1. **Tool Calling 四段式**：意图（ToolCall JSON）→ 强校验 → 执行 → 回填（ToolResponseMessage）。这是 Agent 的原子操作。
2. **校验分两层**：框架 `ToolCallValidator` 只管协议完整性（防 JSON 截断），**参数值的合法性必须我们自己用 Bean Validation 做**——Spring AI 2.1 没有内置业务校验。
3. **LLM 参数不可信**：所有校验必须在写操作之前；非法意图回填错误而不是崩溃，让模型有机会自我纠正。
4. **异常回填链路**：自定义校验异常 → `FunctionToolCallback.callMethod():125-127` 包装成 ToolExecutionException → `DefaultToolCallingManager:405-407` 转成回填消息。这保证一个坏工具调用不会拖垮整个 Agent。
5. **工具定义两种方式**：`FunctionToolCallback.builder()` 编程式（控制力强）、`@Tool`+`@ToolParam` 注解式（要用 `-parameters` 或 `@ToolParam` 保住参数名）。

---

## 验收清单

- [ ] pom 加了 spring-ai-model + jakarta.validation + hibernate-validator + expressly，编译通过
- [ ] 两个 DTO 用注解声明了校验规则，能说清 @NotBlank/@NotNull/@Min/@Max/@Pattern/@Size 的区别
- [ ] `validate()` 闸门在**两个工具入口都调用了**，且在写操作之前
- [ ] 用 `AssistantMessage.builder().toolCalls(...)` 手工构造出模型意图（不是老教程的构造器）
- [ ] 四场景输出与上面一致，尤其**场景3/4 后余额仍是 12**（证明非法调用没落库）
- [ ] 能说清"协议层校验 vs 业务层校验"的分工，以及异常为什么会被回填而非崩溃
- [ ] （进阶）`@Tool` 方式加 `-parameters`/`@ToolParam` 后参数映射正确

---

## 排错复盘（我实测踩过的坑，写给你参考）

| 现象 | 根因 | 修复 |
|---|---|---|
| `@Tool` 单参数调用得到 `"null 晴"` | 参数名没保留到字节码，框架无法把 JSON key 映射到形参 | 参数标 `@ToolParam`，或编译加 `-parameters`，两者都做最稳 |
| 启动报 `NoClassDefFoundError: jakarta/el/ExpressionFactory` | Hibernate Validator 缺 EL 实现 | 加 `org.glassfish.expressly:expressly:6.0.0` |
| `new AssistantMessage(content, toolCalls)` 编译不过 | 2.1 构造器改 protected | 用 `AssistantMessage.builder().toolCalls(...).build()` |
| `ToolCallingManager` 类找不到 | 包名猜错 | 正确是 `org.springframework.ai.model.tool.ToolCallingManager`（不是 `org.springframework.ai.tool`） |
| 把 `@NotBlank` 贴到 `Integer` 字段报 UnexpectedTypeException | `@NotBlank` 只支持 CharSequence | 数值用 `@NotNull` + `@Min/@Max` |
| 中文编译"GBK 不可映射字符" | Maven 默认平台编码 | pom 加 `project.build.sourceEncoding=UTF-8` |
