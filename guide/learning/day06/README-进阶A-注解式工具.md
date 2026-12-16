# Day 6 · 进阶 A：注解式工具 `@Tool` / `@ToolParam`

> 学习路线：第 2 周 · Day6 Tool Calling 的进阶补充
> 主文档：[README.md](README.md)（编程式 `FunctionToolCallback` 版本，1 读 1 写）+ [深度解读-注解式工具与参数名机理.md](深度解读-注解式工具与参数名机理.md)
> 状态：**主工程实测编译通过 + 四场景运行验证**（2026-12-16，mock 模型输出，不依赖 Key/网络）
> 代码落点：`server/src/main/java/com/ai/kb/agent/tool/`（`LeaveTools.java` + `ToolAnnotationDemo.java`）
>
> **关于 `-parameters` 的重要修正**：早期版本文档让你在 pom 手动加 `<parameters>true</parameters>`——那是**裸 Maven 工程**才需要的。本项目用 Spring Boot parent（`spring-boot-starter-parent:4.2.0`），它**默认就保留了形参名**，实测 schema key 是 `q`/`r` 而非 `arg0`，**不用额外配**。如果你在裸工程里练习，才需要加那个配置。详见 Step 5 与排错复盘。

## 本日文档

| 文档 | 内容 | 类型 |
|---|---|---|
| README-进阶A-注解式工具.md（本文） | 用 `@Tool` 把普通 Java 方法变成工具，`MethodToolCallbackProvider` 批量收集，走同一条 ToolCallingManager 链路 | 动手主线 |
| 深度解读-注解式工具与参数名机理.md | 反射收集链路 + JSON Schema 生成 + `参数名丢失（arg0）`坑的源码级根因 + 编程式 vs 注解式对照 | 原理深挖 |

> **每日文档规范**：关键点含「设计原理 + 真实源码解读（带 file:line）+ 参数机理 + 使用场景」，源码一律来自 `spring-ai-model-2.1.0-sources.jar` 解包，不凭记忆编造。

---

## 为什么要学这个（今天拿到什么）

上午你用**编程式** `FunctionToolCallback.builder(name, fn)` 定义了 2 个工具。企业里更常见的是**注解式**——在普通方法上贴 `@Tool`，用 `@ToolParam` 描述参数，然后一次性把整个对象交给框架，框架反射扫描自动生成工具。

1. **两种工具定义方式都要会**：编程式控制力强、能直接看到 builder；注解式代码更干净，方法即工具，Spring Boot 项目里主流。
2. **底层是同一条链路**：不管哪种方式，最后都变成 `ToolCallback` 交给 `ToolCallingManager`——上午学的四段链路一点没变。
3. **踩透一个高频坑**：参数名丢失。这是注解式工具最容易翻车的地方，今天用源码 + 实测把它钉死。

---

## 前置检查 / 目录结构

沿用上午的工程即可，依赖（`spring-ai-model` + Bean Validation 三件套）完全相同，不用改。

**关于 `<parameters>true</parameters>`**：本项目继承 `spring-boot-starter-parent`，它默认配置了 `-parameters`（形参名保留），**无需手动添加**。实测生成的 schema key 是正确的 `q`/`r`。只有在**不继承 Spring Boot parent 的裸 Maven 工程**里练习时，才需要在 `maven-compiler-plugin` 里加：

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <parameters>true</parameters>   <!-- 裸工程才需要；Spring Boot parent 已默认开启 -->
  </configuration>
</plugin>
```

要敲的文件（建议独立包 `demo`，一个文件装下全部）：

```
day06-practice/
├── pom.xml                （在上午基础上加 <parameters>true</parameters>）
└── src/main/java/demo/
    └── ToolAnnotationDemo.java    # DTO + 工具类 + 主流程
```

---

## Step 1 · 写工具类：用 `@Tool` 把方法标记为工具

**原理**：`@Tool` 贴在方法上，等于告诉框架"这个方法可以作为工具暴露给模型"。`name` 是模型按名字调用它的标识，`description` 是模型判断"该不该调、怎么填参"的依据——**description 写得清不清楚，直接决定模型会不会正确调用**，这不是给程序员看的注释，是给模型看的说明书。

先看注解本身的定义（源码 `Tool.java:34-37`, `:54-80`）：

```java
@Target({ ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Tool {
    String name() default "";                    // 工具名，空则用方法名
    String description() default "";             // 描述，空则用方法名
    boolean returnDirect() default false;        // 结果直接返回给调用方，不再交回模型
    boolean requiresConfirmation() default false;// 2.1 新增：调用前需人工确认
    Class<? extends ToolCallResultConverter> resultConverter() default DefaultToolCallResultConverter.class;
}
```

**参数机理（`ToolUtils.java:57-83`）**：`name` 留空 → 回退方法名（`:65`）；`description` 留空 → 也回退方法名（`:82`）。框架还会校验工具名合法性（`:52` 正则 `^[a-zA-Z0-9_\.-]+$`，含空格/括号只告警不报错）。所以**别偷懒不写 description**，否则模型拿到的方法名描述几乎没有语义。

先敲 DTO 和工具容器类（DTO 与上午相同，用注解声明校验规则）：

```java
public static class LeaveBalanceQuery {
    @NotBlank(message = "employeeId 不能为空")
    @Pattern(regexp = "E\\d{4}", message = "employeeId 格式应为 E + 4位数字，如 E1001")
    private String employeeId;
    // getter / setter
}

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

工具容器类——两个 `@Tool` 方法，入口照样挂 `validate()` 闸门：

```java
public static class LeaveTools {
    private final Validator validator;
    private final Map<String, Integer> balance;

    LeaveTools(Validator validator, Map<String, Integer> balance) {
        this.validator = validator;
        this.balance = balance;
    }

    private <T> void validate(T obj) {
        Set<ConstraintViolation<T>> violations = validator.validate(obj);
        if (!violations.isEmpty()) {
            String msg = violations.stream()
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining("; "));
            throw new ToolValidationException("参数校验失败: " + msg);
        }
    }

    @Tool(name = "queryLeaveBalance", description = "查询指定员工的剩余年假天数。")
    public String query(@ToolParam(description = "员工号，形如 E1001") LeaveBalanceQuery q) {
        validate(q);                              // ★ 执行前强校验，注解式也绝不能省
        int left = balance.getOrDefault(q.getEmployeeId(), 0);
        return "员工 " + q.getEmployeeId() + " 年假余额：" + left + " 天";
    }

    @Tool(name = "submitLeaveRequest", description = "提交年假申请，days 1~20。")
    public String submit(@ToolParam(description = "请假请求：employeeId/days/reason") LeaveRequest r) {
        validate(r);                              // ★ 执行前强校验
        int left = balance.getOrDefault(r.getEmployeeId(), 0);
        if (r.getDays() > left) {
            throw new ToolValidationException("余额不足：" + r.getEmployeeId()
                    + " 仅剩 " + left + " 天，申请 " + r.getDays() + " 天");
        }
        balance.put(r.getEmployeeId(), left - r.getDays());
        return "请假申请已提交：" + r.getEmployeeId() + " 请假 " + r.getDays()
                + " 天，事由=" + r.getReason() + "，剩余年假 " + balance.get(r.getEmployeeId()) + " 天";
    }
}
```

**关键点**：注解式框架**不自动校验参数值**——`@NotBlank`/`@Min` 这些注解只是声明规则，`validate(q)` 这道闸门还是得我们自己在方法入口调用。这一段和上午完全一样，只是"工具的定义方式"变了，"校验逻辑"没变。

---

## Step 2 · `@ToolParam` 给参数写说明书

**原理**：`@ToolParam` 贴在参数上（`ToolParam.java:31-45`），两个作用：
- `description`：写进 JSON Schema 的 `properties.<参数名>.description`，**模型靠这个理解该填什么**；
- `required`：默认 `true`（`:39`），决定这个参数在不在 schema 的 `required` 数组里。

源码里读这两个值的逻辑（`JsonSchemaGenerator.java:270-289`）：

```java
private static String getMethodParameterDescription(Method method, int index) {
    Parameter parameter = method.getParameters()[index];
    var toolParamAnnotation = parameter.getAnnotation(ToolParam.class);
    if (toolParamAnnotation != null && StringUtils.hasText(toolParamAnnotation.description())) {
        return toolParamAnnotation.description();      // ← 你的描述进了 schema
    }
    // ... 还认 @JsonPropertyDescription / @Schema(description)
    return null;
}
```

> **注意**：`required` 的判定不止看 `@ToolParam`，还认 `@JsonProperty(required)`、`@Schema`、`@Nullable`（源码 `JsonSchemaGenerator.java:232-257`）。都不写就默认 required。所以想让参数可选，标 `@ToolParam(required=false)` 或 `@Nullable`。

---

## Step 3 · `MethodToolCallbackProvider` 批量收集工具

**原理**：不用像上午那样一个个 `FunctionToolCallback.builder()`，把装工具的**对象**丢给 Provider，它反射扫描所有 `@Tool` 方法，自动生成 `ToolCallback[]`。

```java
ToolCallback[] tools = MethodToolCallbackProvider.builder()
        .toolObjects(new LeaveTools(validator, balance))
        .build()
        .getToolCallbacks();
```

**源码链路（`MethodToolCallbackProvider.java`）**：

```
builder()                          :139
 └ toolObjects(obj)                :150-154  收进 List<Object>
 └ build()                         :156-158  → 构造器 :59-65
      ├ assertToolAnnotatedMethodsPresent()  :67-83  扫 @Tool 方法，一个都没有就抛异常
      └ getToolCallbacks()          :85-108
           └ 每个 @Tool 方法 → MethodToolCallback.builder()  :94-100
                .toolDefinition(ToolDefinitions.from(toolMethod))  ← 这里生成 JSON Schema
                .toolMethod(toolMethod).toolObject(toolObject)
```

**踩坑点**：如果你传的对象里一个 `@Tool` 方法都没有，构造时就抛 `IllegalArgumentException: No @Tool annotated methods found in ...`（源码 `:77-80`）——它还会提示你"是不是想传 ToolCallback，该用 `.tools()`"。这是框架在帮你区分两种定义方式。

---

## Step 4 · 走同一条 ToolCallingManager 链路

**原理**：拿到 `ToolCallback[]` 之后，后面和上午**一模一样**——构造带 ToolCall 的 `AssistantMessage`、`Prompt` 携带工具定义、`manager.executeToolCalls()` 执行回填。这就是"两种定义方式、同一条执行链"的实证。

```java
ToolCallingManager manager = DefaultToolCallingManager.builder().build();

AssistantMessage toolCallMsg = AssistantMessage.builder()
        .content("")
        .toolCalls(List.of(new AssistantMessage.ToolCall(
                "call_1", "function", "submitLeaveRequest", arguments)))
        .build();
ChatResponse response = new ChatResponse(List.of(new Generation(toolCallMsg)));
Prompt prompt = Prompt.builder()
        .messages(List.<Message>of(new UserMessage("帮我处理请假")))
        .chatOptions(DefaultToolCallingChatOptions.builder().toolCallbacks(tools).build())
        .build();
ToolExecutionResult result = manager.executeToolCalls(prompt, response);
```

---

## Step 5 · ★ 关键差异：DTO 参数的 arguments 要按参数名包裹

这是注解式和编程式**最容易踩的差异**，务必理解：

- 上午编程式：`inputType(LeaveRequest.class)`，框架把 arguments **整个 JSON** 反序列化成 DTO，所以传 `{"employeeId":"E1001","days":3,...}`（平铺）。
- 今天注解式：方法参数是 `LeaveRequest r`（单个 DTO 参数），框架 `MethodToolCallback.buildMethodArguments():148-155` 是**按参数名 `r` 从 arguments 的 Map 里取值**，再转成 DTO。所以 arguments 必须写成 `{"r":{...}}`——外面这层 key 是**形参名**。

```java
run(manager, tools, "场景1 合法读", "queryLeaveBalance", "{\"q\":{\"employeeId\":\"E1001\"}}");
run(manager, tools, "场景2 合法写", "submitLeaveRequest",
        "{\"r\":{\"employeeId\":\"E1001\",\"days\":3,\"reason\":\"家中有事\"}}");
```

源码铁证（`MethodToolCallback.java:153`）：

```java
Object rawArgument = toolInputArguments.get(parameter.getName());  // ← 按形参名 r/q 取值
return buildTypedArgument(rawArgument, parameter.getParameterizedType());
```

> 好消息：真实调用时**不用你手拼这个 JSON**——模型看 JSON Schema 会自己生成 `{"r":{...}}`（我们下面打印的 schema 里 `properties.r` 就是这么来的）。这里手写是为了 mock 模型输出做验证。

---

## Step 6 · 打印工具定义，亲眼看见 JSON Schema

在开始跑场景前，先把生成的工具定义打出来看一眼——理解"模型看到的是什么"：

```java
for (ToolCallback t : tools) {
    System.out.println("name=" + t.getToolDefinition().name());
    System.out.println("desc=" + t.getToolDefinition().description());
    System.out.println("inputSchema=" + t.getToolDefinition().inputSchema());
}
```

我的实测输出（节选 `submitLeaveRequest`）：

```json
{
  "$schema" : "https://json-schema.org/draft/2020-12/schema",
  "type" : "object",
  "properties" : {
    "r" : {
      "type" : "object",
      "properties" : {
        "days" : { "type" : "integer", "format" : "int32" },
        "employeeId" : { "type" : "string" },
        "reason" : { "type" : "string" }
      },
      "required" : [ "days", "employeeId", "reason" ],
      "description" : "请假请求：employeeId/days/reason"
    }
  },
  "required" : [ "r" ]
}
```

看到没——`@ToolParam` 的 description 进了 `properties.r.description`，DTO 字段展开了，`@NotBlank/@NotNull` 让字段进了 `required`。**这份 schema 就是发给模型的工具说明书**。

---

## Step 7 · 跑四场景，验证与编程式版一致

| 场景 | arguments | 预期 |
|---|---|---|
| 1 合法读 | `{"q":{"employeeId":"E1001"}}` | 回填余额 15 天 |
| 2 合法写 | `{"r":{... days:3 ...}}` | 提交成功，15→12 |
| 3 参数非法 | `{"r":{... days:-5 ...}}` | `@Min` 拦截，余额不变 |
| 4 业务规则 | `{"r":{... days:100 ...}}` | `@Max` 拦截，余额不变 |

**我的实测输出**：

```
========== Day6 进阶A 注解式工具四场景 ==========

---------- 场景1 合法读 ----------
回填结果: "员工 E1001 年假余额：15 天"

---------- 场景2 合法写 ----------
回填结果: "请假申请已提交：E1001 请假 3 天，事由=家中有事，剩余年假 12 天"

---------- 场景3 days=-5 拦截 ----------
回填结果: 参数校验失败: days days 至少为 1 天

---------- 场景4 days=100 拦截 ----------
回填结果: 参数校验失败: days days 不能超过 20 天

最终余额: {E1002=8, E1001=12}
```

**验收关键点**：最后 `{E1001=12}` 证明场景 3/4 的非法调用没落库——和上午编程式版**结果完全一致**，只是工具定义方式不同。

---

## 排错复盘：`-parameters` 参数名丢失（今天最重要的坑）

**先说本项目的实测结论**：主工程继承 Spring Boot parent，默认保留形参名，四场景无需任何额外配置即通过（schema key 为 `q`/`r`）。下面的坑针对**裸 Maven 工程**——我专门在无 parent 的临时工程里复现过，作为原理对照。

**现象**：如果裸工程的 `pom.xml` 没配 `<parameters>true</parameters>`，注解式工具的参数名会从 `q`/`r` 变成 `arg0`/`arg1`。模型拿到的 JSON Schema 是这样：

```json
"properties" : { "arg0" : { ... } },
"required" : [ "arg0" ]
```

模型就会按 `arg0` 填参，但我们的 DTO 字段叫 `employeeId`——对不上，轻则参数全 null，重则校验全失败。

**根因（源码级，已用 javap 实测对照）**：框架两处都依赖**编译进 class 的形参名**：
1. `JsonSchemaGenerator.java:146` 生成 schema 时：`String parameterName = method.getParameters()[i].getName();`
2. `MethodToolCallback.java:153` 执行取值时：`toolInputArguments.get(parameter.getName())`

Java 默认**不**把形参名写进 class 的 `MethodParameters` 属性，只有加 `-parameters` 编译才会写。我用 javap 对照实测：
- 带 `<parameters>true</parameters>`：`javap -v` 能看到 `MethodParameters: Name ... q`
- 不带：`MethodParameters` 属性**整个消失**，运行时 `getName()` 返回 `arg0`

**修复**（两个都做最稳）：
1. pom 的 `maven-compiler-plugin` 加 `<parameters>true</parameters>`；
2. 每个参数标 `@ToolParam(description=...)`。

> **通用排查思路**：注解式工具参数填不进去 / 拿到 null / schema key 是 `arg0`——先 `javap -v YourClass | grep MethodParameters` 看形参名在不在，没有就是编译没开 `-parameters`。这一条能省你半小时。

---

## 核心结论（面试能讲的）

1. **工具定义两种方式**：编程式 `FunctionToolCallback.builder()`（控制力强）、注解式 `@Tool` + `MethodToolCallbackProvider`（代码干净、企业主流），最终都变成 `ToolCallback` 走同一条 `ToolCallingManager` 链路。
2. **`@Tool` 的描述是给模型看的**：`name`/`description` 直接进工具定义，决定模型能否正确调用；留空会回退方法名（`ToolUtils:65/82`）。
3. **`@ToolParam` 进 JSON Schema**：`description`→`properties.<name>.description`，`required` 默认 true；还认 `@Nullable`/`@JsonProperty`/`@Schema`。
4. **参数名必须保住**：框架生成 schema 和取值都用 `parameter.getName()`（`JsonSchemaGenerator:146`、`MethodToolCallback:153`），不开 `-parameters` 就退化成 `arg0`——这是注解式的头号坑。
5. **校验逻辑不随定义方式变**：注解式框架同样不校验参数值，`validate(dto)` 闸门必须自己在方法入口调用，且在任何写操作之前。

## 验收清单

- [ ] 理解 `-parameters` 机理：主工程（Spring Boot parent）默认保留形参名；裸工程需手动加 `<parameters>true</parameters>`
- [ ] 两个 `@Tool` 方法都写了 `name` 和 `description`，参数标了 `@ToolParam`
- [ ] 用 `MethodToolCallbackProvider.builder().toolObjects(...).build().getToolCallbacks()` 收集到 2 个工具
- [ ] 打印出 JSON Schema，能看到 `@ToolParam` 的 description 和 DTO 展开的 required 字段
- [ ] 能说清注解式 arguments 为什么要 `{"r":{...}}` 包裹（形参名 key）
- [ ] 四场景输出与上面一致，场景 3/4 后余额仍是 12
- [ ] 能说清 `-parameters` 坑的源码根因（两处 `parameter.getName()`）
