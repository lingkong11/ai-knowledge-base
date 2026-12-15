# 深度解读 · DashScopeChatModel 与 temperature

> 本文是 Day1 的原理补充。要求：**基于真实源码**解读，不凭记忆编造。
> 源码来源：本地依赖包 `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/spring-ai-alibaba-dashscope-2.1.0.1-sources.jar`，解包后逐行阅读。
> 版本：Spring AI Alibaba 2.1.0.1 / Spring AI 2.1.0 / Boot 4.2.0 / Java 17
> 核验日期：2026-12-15

---

## 一、DashScopeChatModel 是什么（先建立直觉）

它是一个**适配器（Adapter）**：把 Spring AI 的标准接口 `ChatModel` 翻译成阿里百炼 DashScope 的 HTTP 协议。

一句人话：Spring AI 规定了一个"插座标准"（`ChatModel.call()`），各家模型厂商做一个"插头"插上去。`DashScopeChatModel` 就是阿里百炼这个插头。你的业务代码只认插座，不认插头品牌——这就是 Day1 "可替换性"的底层支撑。

类声明（源码 `DashScopeChatModel.java:106`）：

```java
public final class DashScopeChatModel implements ChatModel {
```

`final` + `implements ChatModel`：不可被继承，但实现了标准接口。

---

## 二、构造器里那 5 个参数到底装了什么

我们 Demo 里的写法：

```java
this.chatModel = new DashScopeChatModel(api, options,
        ToolCallingManager.builder().build(),
        new RetryTemplate(),
        ObservationRegistry.NOOP);
```

对照源码 `DashScopeChatModel.java:136-158`，这 5 个参数是：

| 参数 | 类型 | 作用 | 我们传的值是什么意思 |
|---|---|---|---|
| `dashScopeApi` | `DashScopeApi` | 真正发 HTTP 的客户端（装了 apiKey、baseUrl） | `DashScopeApi.builder().apiKey(key).build()` |
| `defaultOptions` | `DashScopeChatOptions` | 默认参数（model、temperature…） | 我们设了 qwen-plus + temperature |
| `toolCallingManager` | `ToolCallingManager` | 管理工具调用（Day6 才用到） | 先给个空实现 |
| `retryTemplate` | `RetryTemplate` | 失败重试策略 | 先给空的，Day2 讲韧性时再配 |
| `observationRegistry` | `ObservationRegistry` | 链路追踪/可观测性（耗时、token 埋点） | `NOOP` = 先关闭 |

源码里构造器做的第一件事是**6 个非空断言**（`:145-150`）：

```java
Assert.notNull(dashScopeApi, "dashscopeApi cannot be null");
Assert.notNull(defaultOptions, "defaultOptions cannot be null");
// ... 其余 4 个
```

这就是"防御式编程"——配置错了一启动就报错，而不是等到调用模型时才发现。

> 补充：源码 `:692-753` 还提供了 `DashScopeChatModel.builder()` 的建造者写法，内部默认 `retryTemplate` 是 `maxRetries(0)`（不重试）、默认模型 `qwen-plus`（`:110`、`:696`）。我们用构造器写法是为了让你看清每个依赖；实际项目里 builder 更常用。

---

## 三、`call("问题")` 一路发生了什么（核心源码链路）

你敲的 `chatModel.call("用一句话介绍你自己")`，其实 `call(String)` 是接口里的 default 方法（`ChatModel.java`），它会把字符串包成 `Prompt`，最终走到下面这条链。我把源码串起来：

```
call(Prompt)                    DashScopeChatModel.java:160-166
  └─ buildRequestPrompt()        :674-681   （若 prompt 没带 options，就塞进 defaultOptions）
  └─ internalCall()              :168-190
       ├─ createRequest(prompt)  :399-423   （把 Prompt 翻译成百炼的 ChatCompletionRequest）
       │    └─ toDashScopeChatRequestParameter()  :589-629  ← temperature 在这里进请求
       ├─ RetryUtils.execute(retryTemplate, () ->
       │      dashscopeApi.chatCompletionEntity(...))  :180-181  ← 真正发 HTTP
       └─ toChatResponse(...)    :258-310   （把响应翻译回标准 ChatResponse）
```

逐个关键方法解读：

### 3.1 `call()` 入口（`:160-166`）

```java
public ChatResponse call(Prompt prompt) {
    Assert.notNull(prompt, "Prompt must not be null");
    Assert.isTrue(!CollectionUtils.isEmpty(prompt.getInstructions()), "Prompt messages must not be empty");
    Prompt requestPrompt = buildRequestPrompt(prompt);
    return internalCall(requestPrompt, null);
}
```

两件事：校验非空 → 交给 `internalCall`。注意它返回的是 `ChatResponse` 对象（含 token 统计、finishReason 等），我们用的 `call(String)` 便捷方法只取了里面的文本字符串。**Day1 先用字符串，后面讲 token 计量时会回到 `ChatResponse`**。

### 3.2 `createRequest()` 翻译请求（`:399-423`）

```java
DashScopeChatOptions requestOptions = (DashScopeChatOptions) prompt.getOptions();
...
return ChatCompletionRequest.builder()
    .model(requestOptions.getModel())                          // 模型名
    .input(new Input(... toDashScopeMessage(...) ...))         // 消息列表
    .parameters(toDashScopeChatRequestParameter(requestOptions, toolDefinitions))  // 参数(含temperature)
    .build();
```

**设计要点**：Spring AI 的 `Message`（SystemMessage/UserMessage）被翻译成百炼自己的 `ChatCompletionMessage`（`:425-496`）。这一层就是"标准抽象 → 厂商协议"的翻译层，也是你自己手写 HTTP 时最容易出错、而现在被框架接管的部分。

### 3.3 `internalCall()` 真正发请求（`:168-190`）

```java
ResponseEntity<ChatCompletion> completionEntity = RetryUtils.execute(this.retryTemplate,
        () -> this.dashscopeApi.chatCompletionEntity(request, getAdditionalHttpHeaders(prompt), ...));
```

再往下钻到 `DashScopeApi.java:244-266`——这是**真实发 HTTP 的地方**：

```java
return this.restClient.post()
        .uri(chatCompletionUri)                 // 默认 https://dashscope.aliyuncs.com + 兼容模式路径
        .headers(headers -> {
            headers.addAll(additionalHttpHeader);
            addDefaultHeadersIfMissing(headers);  // 这里会加 Bearer apiKey
        })
        .body(chatRequest)                       // 就是上面 createRequest 造的对象
        .retrieve()
        .toEntity(ChatCompletion.class);
```

apiKey 怎么进去的？`DashScopeApi.java:215-216`：

```java
if (!(apiKey instanceof NoopApiKey)) {
    h.setBearerAuth(apiKey.getValue());   // Authorization: Bearer sk-xxx
}
```

默认 baseUrl 常量（javap -constants 核验）：`DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com"`。

**结论**：你没写一行 HTTP 代码，但框架帮你做了：拼 URL、加鉴权头、序列化 JSON、解析响应、失败重试、可观测埋点。这就是 Day1 核心结论"标准抽象"的实物证据。

---

## 四、temperature 深度解析

### 4.1 作用（What）

控制模型输出**随机性**的参数。同样的提示词，temperature 不同，答案的"发散程度"不同。这也是我们 Day1 "同一问题问 3 次答案不一致"现象的直接开关。

### 4.2 原理（How）—— 它动了模型输出的哪一步

大模型生成每个词时，会先给词表里所有候选词打一个原始分数（logit），再用 softmax 把分数转成概率，然后**按概率抽样**选出下一个词。temperature 插在 softmax 之前，做的是一件事：**把每个 logit 除以 T**。

softmax 公式：`P(token_i) = exp(logit_i / T) / Σ exp(logit_j / T)`

- **T 很小（→0）**：除以一个很小的数 → logit 差距被放大 → softmax 后最高分词概率接近 1 → 几乎每次都选它 → **输出确定、可复现**。
- **T 变大（>1）**：除以一个大数 → logit 差距被压缩 → 各词概率被拉平 → 低分词也有机会被抽中 → **输出随机、有创意**。
- **T = 0（部分实现视为贪心）**：每次必选概率最高的词。

上面的交互图就是这件事：拖动滑块，柱子高度（概率分布）从"尖锐"变"平坦"。

### 4.3 在源码里 temperature 是怎么传下去的（证据链）

这是最容易被"讲成玄学"的地方，我们用源码坐实它：

**第 1 站**：类型定义是 `@Nullable Double`（`DashScopeChatOptions.java:57`）：

```java
private final @Nullable Double temperature;
```

**第 2 站**：我们 builder 里设的值被存进去、通过 getter 取出（`:227-229`）：

```java
public @Nullable Double getTemperature() {
    return this.temperature;
}
```

**第 3 站**：`DashScopeChatModel.toDashScopeChatRequestParameter()`（`:598-600`）把它写进请求参数：

```java
return Parameters.builder()
    .temperature(toFloat(options.getTemperature()))   // ← 就是这一行
    .topP(toFloat(options.getTopP()))
    .topK(options.getTopK())
    ...
```

**第 4 站**：`toFloat()`（`:631-633`）做 Double → Float 转换（百炼协议用 float）：

```java
private @Nullable Float toFloat(@Nullable Double value) {
    return value != null ? value.floatValue() : null;
}
```

**第 5 站**：`createRequest()` 把 `parameters` 塞进 `ChatCompletionRequest`（`:421`），最终由 `chatCompletionEntity()` 序列化成 JSON 发给服务端。

> **关键细节**：源码里 temperature 是 `@Nullable`，如果为 null 就不设置，用服务端默认值。**它本身不做范围校验**——校验在百炼服务端。所以范围要以百炼文档为准（常见 0~2，qwen 系列常用区间约 0~1），SDK 层不会拦你。

### 4.4 默认值与取值范围（用事实说话）

| 项 | 结论 | 依据 |
|---|---|---|
| SDK 默认值 | null（不主动设，交给服务端默认） | `DashScopeChatOptions.java:57` 是 `@Nullable Double`，Builder 未给默认值 |
| 我们 Demo 的值 | 0.8 | 我们自己的 `application.yml` |
| 常见范围 | 0 ~ 2（以百炼服务端为准） | SDK 不校验，实际限制在服务端 |
| 是否进 JSON | 是，字段名 `temperature` | `DashScopeChatModel.java:599` → 请求参数 |

### 4.5 使用场景怎么选（实战表）

| 场景 | 建议 temperature | 原因 |
|---|---|---|
| 事实问答 / RAG 依据文档回答 | 0 ~ 0.3 | 要稳定、忠实原文，别自由发挥 |
| 代码生成 | 0 ~ 0.2 | 代码要确定、可复现，别"创意" |
| 日常聊天 / 通用助手 | 0.7 ~ 0.9 | 平衡自然与稳定（我们 Demo 用 0.8） |
| 创意写作 / 头脑风暴 | 1.0 ~ 1.5 | 要多样性和惊喜 |
| 需要每次一样（测试/审计） | 0 或配合 `seed` | 见源码 `:613` 也支持 `seed` 参数 |

### 4.6 面试怎么讲（30 秒版本）

> "temperature 控制 LLM 输出的随机性。原理是 it scales the logits before softmax —— divide by T。T 小分布尖锐、输出确定，适合事实问答和代码；T 大分布平坦、有创意。在 Spring AI Alibaba 里，它是 `DashScopeChatOptions` 的 `@Nullable Double` 字段，通过 `toDashScopeChatRequestParameter()` 写进百炼请求的 `parameters`。注意 SDK 层不校验范围，限制在服务端。我们测试 LLM 应用时不断言文本一致，就是因为即使 temperature 固定，采样仍有随机性——所以断言结构、token、分帧。"

---

## 五、这一节对应到"工程能力"的取值点

- **能讲清一条完整调用链**：`call → createRequest → toDashScopeChatRequestParameter → chatCompletionEntity → HTTP`。这是"你不是只会调 API，而是懂框架在干嘛"的证据。
- **能解释一个参数从配置到服务端的全过程**：`application.yml` → `@Value` → Options → Request JSON。这条链是 Day9 "配置分层与密钥"的预演。
- **能用场景反推参数**：不是背"temperature 是随机性"，而是"代码生成我会调低，因为它要可复现"。

---

## 六、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| 类实现 ChatModel | `DashScopeChatModel.java:106` |
| 5 参数构造器与 6 个断言 | `DashScopeChatModel.java:136-158` |
| call() 入口 | `DashScopeChatModel.java:160-166` |
| internalCall() 与重试发请求 | `DashScopeChatModel.java:168-190` |
| createRequest() 翻译请求 | `DashScopeChatModel.java:399-423` |
| temperature 写入请求参数 | `DashScopeChatModel.java:598-600` |
| Double→Float 转换 | `DashScopeChatModel.java:631-633` |
| temperature 类型 @Nullable Double | `DashScopeChatOptions.java:57` |
| temperature getter | `DashScopeChatOptions.java:227-229` |
| 真实 HTTP POST 与 Bearer 鉴权 | `DashScopeApi.java:244-266`、`:215-216` |
| 默认 baseUrl | `DashScopeApiConstants.DEFAULT_BASE_URL`（javap -constants 核验） |
| Builder 默认模型 qwen-plus | `DashScopeChatModel.java:110`、`:696` |
