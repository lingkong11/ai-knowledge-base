# 深度解读 · Tool Calling 执行链路与 Bean Validation 强校验

> 基于真实源码，来源：
> - `E:/repo/org/springframework/ai/spring-ai-model/2.1.0/spring-ai-model-2.1.0-sources.jar`
> - `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/spring-ai-alibaba-dashscope-2.1.0.1-sources.jar`
> 版本：Spring AI 2.1.0 / Spring AI Alibaba 2.1.0.1；核验日期：2026-12-16
> 所有 file:line 均已解包逐行核对，不凭记忆编造。

## 一、是什么（建立直觉）

Tool Calling 是**让大模型"提出"要调用哪个函数、带什么参数，由 Java 真正执行并把结果送回模型**的机制。模型自己不能执行代码——它只输出一个结构化的"调用意图"，执行力完全在 Java 侧。

框架里的核心接口是 `ToolCallback`（`ToolCallback.java`），一个工具 = 一份定义（给模型看）+ 一个可执行函数（Java 执行）：

```java
public interface ToolCallback {
  ToolDefinition getToolDefinition();   // name + description + inputSchema，发给模型
  default ToolMetadata getToolMetadata();
  String call(String);                  // 入参是 JSON 字符串，返回 JSON/文本
  default String call(String, ToolContext);
}
```

直觉：`getToolDefinition()` 是"说明书"（告诉模型有哪些工具、怎么填参数），`call()` 是"开关"（真正执行）。今天的安全课题聚焦在 `call()` 之前——**不能让说明书描述的参数被模型随便填进开关**。

---

## 二、两种工具定义方式的构造器拆解

### 方式一：编程式 `FunctionToolCallback`

`FunctionToolCallback.builder(name, function)`（`FunctionToolCallback.java:147` 起）把 Java 函数包装成 ToolCallback。Builder 方法（javap 实测）：

| 方法 | 作用 | 我们传的值 |
|---|---|---|
| `.description(String)` | 工具说明，模型据此决策 | "提交年假申请…days 1~20" |
| `.inputType(Type)` | 参数 DTO 类型，框架据此反序列化 JSON | `LeaveRequest.class` |
| `.inputSchema(String)` | 自定义 JSON Schema（不传则从 inputType 推断） | 不传 |
| `.toolMetadata(ToolMetadata)` | 是否 returnDirect、是否需确认 | 不传（默认） |
| `.toolCallResultConverter(...)` | 返回值如何序列化 | 不传（默认转 JSON） |

### 方式二：注解式 `@Tool` / `@ToolParam`

`@Tool`（`Tool.java`）有 5 个属性：`name()`、`description()`、`returnDirect()`、`requiresConfirmation()`、`resultConverter()`。`@ToolParam`（`ToolParam.java`）有 `required()`、`description()`。

`MethodToolCallbackProvider.builder().toolObjects(obj...).build().getToolCallbacks()` 扫描对象上的 `@Tool` 方法批量生成回调。

**关键机理——参数名怎么进 JSON Schema**：框架需要把方法形参名写进 inputSchema（模型才知道 JSON key 叫 `city`）。Java 默认不保留形参名到字节码，所以有两个途径：
1. 形参标 `@ToolParam(description="城市名")` —— 显式给名字和说明（推荐，还能带 description）
2. `javac -parameters` / Maven `<parameters>true</parameters>` —— 保留形参名（实测：两者都不做时调用得到 `"null 晴"`，参数映射失败）

---

## 三、核心源码链路（从"模型给意图"到"结果回填"）

以 `manager.executeToolCalls(prompt, response)` 为入口，逐层下钻：

```
ToolCallingManager.executeToolCalls(prompt, response)       ToolCallingManager.java（接口）
  └ DefaultToolCallingManager.doExecuteToolCalls()          DefaultToolCallingManager.java:215-249
       ├ 找含 toolCalls 的 Generation                        :220-223
       │    （没有 → throw "No tool call requested"  :225-227）
       ├ buildToolContext()                                  :231, :251-260
       └ executeToolCall(prompt, assistantMessage, ...)      :273-419
            ├ 从 prompt.getOptions() 取 toolCallbacks        :275-280
            ├ ToolCallLimits 判重/限流                        :301-347
            ├ 逐个 toolCall 循环                              :304-414
            │    ├ 取 arguments JSON                          :349-362
            │    ├ resolveToolCallback(name) 找工具           :364-372
            │    ├ toolCallback.call(arguments, ctx)          :403   ★真正执行
            │    │    └ FunctionToolCallback.call()           FunctionToolCallback.java:101-116
            │    │         ├ jsonHelper.fromJson → DTO        :108   ★反序列化
            │    │         ├ function.apply(request, ctx)     :120   ★调用我们的函数
            │    │         └ 异常包装成 ToolExecutionException :125-127
            │    ├ catch ToolExecutionException → 错误文本     :405-407  ★异常回填
            │    └ new ToolResponse(id, name, result)         :412-413  ★结果回填
            └ ToolResponseMessage.builder().responses(...).build()  :417

ToolExecutionResult.buildGenerations()                       ToolExecutionResult.java:67-71
  └ 从 conversationHistory 取最后一条 ToolResponseMessage，包成 Generation 交回模型
```

### 关键片段 1：工具执行与异常回填（`DefaultToolCallingManager.java:396-413`）

```java
String toolCallResult = ToolCallingObservationDocumentation.TOOL_CALL
    .observation(...)
    .observe(() -> {
        String toolResult;
        try {
            toolResult = toolCallback.call(finalToolInputArguments, toolContext);   // :403
        }
        catch (ToolExecutionException ex) {
            toolResult = this.toolExecutionExceptionProcessor.process(ex);          // :405-407
        }
        observationContext.setToolCallResult(toolResult);
        return toolResult;
    });

toolResponses.add(new ToolResponseMessage.ToolResponse(toolCall.id(), toolName,
        toolCallResult != null ? toolCallResult : ""));                              // :412-413
```

**设计要点**：框架把"工具执行"包在观测（Observation）里做埋点，并用 try-catch 兜住 `ToolExecutionException`——**异常被转成一段字符串回填给模型，而不是抛出去中断流程**。这就是"一个坏工具调用不拖垮 Agent"的源码级保证。也解释了为什么我们自定义的校验异常最终能变成一句友好的错误回填。

### 关键片段 2：参数反序列化（`FunctionToolCallback.java:96-128`）

```java
public String call(String toolInput, @Nullable ToolContext toolContext) {
    Assert.notNull(toolInput, "toolInput cannot be null");
    I request = jsonHelper.fromJson(toolInput, this.toolInputType);   // :108 JSON → DTO
    O response = doCall(request, toolContext);                        // :109
    return this.toolCallResultConverter.convert(response, null);      // :115 结果 → 字符串
}

private O callMethod(@Nullable I request, @Nullable ToolContext toolContext) {
    try {
        return this.toolFunction.apply(request, toolContext);         // :120 我们的函数
    }
    catch (ToolExecutionException ex) { throw ex; }
    catch (Exception ex) {
        throw new ToolExecutionException(this.toolDefinition, ex);     // :125-127 包装
    }
}
```

**设计要点**：注意 `:108` 的 `fromJson` —— 模型给的 arguments 是 JSON 字符串，框架**直接反序列化成我们的 DTO**。这一步没有校验！它只保证"能转成对象"，不保证"对象里的值合法"（days=-5 照样能塞进 `Integer days`）。**这正是业务校验必须由我们在 `:120` 的函数里补上的原因**。而 `:125-127` 把函数抛出的任何异常包装成 `ToolExecutionException`，接上了片段1的异常回填链路——这是整条安全链能闭环的关键设计。

---

## 四、参数机理：两层校验（今天最核心的认知）

### 4.1 协议层校验：`DefaultToolCallValidator`（Alibaba 扩展）

源码 `DefaultToolCallValidator.java:43-108`：

```java
public List<ToolCall> validate(List<ToolCall> toolCalls, ChatCompletionFinishReason finishReason) {
    if (toolCalls == null || toolCalls.isEmpty()) return List.of();
    boolean isLengthTruncated = finishReason == ChatCompletionFinishReason.LENGTH;   // :49
    return toolCalls.stream()
        .filter(toolCall -> isValidToolCall(toolCall, isLengthTruncated))            // :52
        .toList();
}
// isValidToolCall :63-84：function 非空(:65)、name 非空(:71)、
//   LENGTH 截断时 arguments 必须是合法 JSON(:77-81)
// isValidJson :94-108：空串算合法（无参工具），否则 Jackson readTree 解析
```

**它管什么**：模型返回的 ToolCall 结构是否完整——`function` 对象在不在、`name` 有没有、如果回答因超长（finishReason=LENGTH）被截断，arguments 的 JSON 是不是半成品。**它过滤掉结构损坏的调用**，防止拿一个残缺 JSON 去反序列化。

**它不管什么**：参数**值**。`days=-5` 是完全合法的 JSON，这层会放行。

> 这是 Alibaba 在 `DashScopeChatModel` 6 参构造器（javap 实测第 6 参是 `ToolCallValidator`）里加的扩展，属于 DashScope 协议适配层。默认实现 `DefaultToolCallValidator`。

### 4.2 业务层校验：`jakarta.validation.Validator`（我们自己写）

这一层框架完全没做（spring-ai-model jar 里搜不到任何 validation 类，已核验）。我们在工具函数入口调用：

```java
Set<ConstraintViolation<T>> violations = validator.validate(obj);
```

**机理**：`Validator` 读取 DTO 字段上的约束注解，逐个检查，返回违反项集合 `Set<ConstraintViolation<T>>`。每个 violation 带 `getPropertyPath()`（哪个字段）和 `getMessage()`（注解里声明的错误文案）。集合非空 = 校验失败。

**为什么必须显式调用**：注解本身只是**元数据**，不会自动生效。`Validator.validate(obj)` 才是执行动作。Spring Boot 里若用 `@Validated` + AOP 可以自动校验 Controller 入参，但**工具函数是我们自己写的普通 lambda，没有 Spring MVC 的参数校验拦截**，所以必须手动 `validator.validate()`。

### 4.3 两层分工对照表

| 维度 | 协议层 `ToolCallValidator` | 业务层 `Validator` |
|---|---|---|
| 归属 | 框架（Alibaba 扩展） | 我们写 |
| 触发点 | 模型响应解析时 | 工具函数执行前 |
| 校验对象 | `ToolCall` 结构 + JSON 完整性 | DTO 字段值 |
| 拦截什么 | function/name 为空、LENGTH 截断的残缺 JSON | days<1、格式错、超长 |
| 放过了什么 | 一切值合法性问题 | JSON 结构本身 |
| 失败后果 | 过滤掉这个 ToolCall | 抛异常 → 回填错误给模型 |

**一句话**：协议层保证"意图没坏"，业务层保证"意图合理"。两层都过，才配执行写操作。

### 4.4 边界值场景表

| 场景 | 参数 | 协议层 | 业务层 | 结果 |
|---|---|---|---|---|
| 合法 | days=3 | 过 | 过 | 执行，余额扣减 |
| 负数 | days=-5 | 过（合法 JSON） | 挡（@Min） | 回填错误，不落库 |
| 超上限 | days=100 | 过 | 挡（@Max） | 回填错误，不落库 |
| 空员工号 | employeeId="" | 过 | 挡（@NotBlank） | 回填错误 |
| 格式错 | employeeId="abc" | 过 | 挡（@Pattern） | 回填错误 |
| 合法但余额不足 | E1002 days=8（余额8）→ 合法; days=9 | 过 | 过（@Max 内） | 业务规则挡（余额检查）| 回填错误 |
| JSON 截断 | arguments 断在 `{"days":` | **挡**（LENGTH 时 isValidJson 失败，源码 :77-81） | 到不了这层 | 框架过滤掉该 ToolCall |

---

## 五、对应到工程能力的取值点

1. **"为什么 LLM 参数必须校验"**：模型可能幻觉出格式错、范围错的参数，尤其小模型或 JSON 截断时。任何写操作（下单、转账、提交）前必须有确定性校验——LLM 的概率输出不能作为数据落库的唯一依据。
2. **"校验异常为什么回填而不是抛崩"**：Agent 是多轮循环，一个工具调用失败应该让模型看到错误并自我纠正（重试/换参数/道歉），而不是让整个会话 500。源码 `:405-407` 就是这个设计。
3. **"两层校验怎么分工"**：协议层是框架兜底（防损坏的结构），业务层是我们的责任（防合法结构里的非法值）。面试时明确这条边界，能体现你没把安全完全甩给框架。
4. **"@Tool 参数映射坑"**：`null` 参数的根因是形参名丢失，`@ToolParam` 或 `-parameters` 二选一。这是个能讲出"我踩过并理解了 Java 字节码参数名机制"的细节。

---

## 六、面试 30 秒话术

> "我的 Tool Calling 是四段式：模型输出 ToolCall 意图，Java 端先做 Bean Validation 强校验，合法才执行，结果回填成 ToolResponseMessage 交给模型。关键点是校验分两层：框架自带的 ToolCallValidator 只保证协议完整、防 JSON 截断，参数值的合法性 Spring AI 并不校验——这块必须用 jakarta.validation 注解在工具函数入口自己校验。校验异常会通过 FunctionToolCallback 包装成 ToolExecutionException，被 ToolCallingManager 兜住转成错误回填，所以坏参数不会落库也不会拖垮 Agent。工具定义我两种都会用，编程式 FunctionToolCallback 和注解式 @Tool，后者要注意 @ToolParam 或 -parameters 保住参数名。"

---

## 七、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| ToolCallback 接口定义（getToolDefinition/call） | ToolCallback.java（接口声明） |
| FunctionToolCallback 反序列化 JSON→DTO | FunctionToolCallback.java:108 |
| 调用我们的函数 | FunctionToolCallback.java:120 |
| 异常包装成 ToolExecutionException | FunctionToolCallback.java:125-127 |
| builder 入口 | FunctionToolCallback.java:147 起 |
| 从响应找含 toolCalls 的 Generation | DefaultToolCallingManager.java:220-223 |
| 无 tool call 抛异常 | DefaultToolCallingManager.java:225-227 |
| 从 prompt.getOptions 取 toolCallbacks | DefaultToolCallingManager.java:275-280 |
| 调用工具 / 异常回填 | DefaultToolCallingManager.java:403 / :405-407 |
| 结果包装成 ToolResponse | DefaultToolCallingManager.java:412-413 |
| 建 ToolResponseMessage | DefaultToolCallingManager.java:417 |
| ToolExecutionResult 取回填消息 | ToolExecutionResult.java:67-71 |
| AssistantMessage.builder().toolCalls() | AssistantMessage.java:167 / :344 |
| ToolCall 是 record(id,type,name,arguments) | AssistantMessage.java:171 |
| Alibaba 协议层校验入口 | DefaultToolCallValidator.java:43-54 |
| function/name 非空校验 | DefaultToolCallValidator.java:63-74 |
| LENGTH 截断时 JSON 完整性校验 | DefaultToolCallValidator.java:77-81 |
| isValidJson（空串合法 + Jackson readTree） | DefaultToolCallValidator.java:94-108 |
| ToolCallValidator 接口 | ToolCallValidator.java（validate 签名） |
| DashScopeChatModel 6 参构造器含 ToolCallValidator | javap 实测构造器签名 |
| @Tool / @ToolParam 属性 | Tool.java / ToolParam.java |
| spring-ai-model 无内置 validation 类 | jar 类清单 grep "valid" 为空（已核验） |
