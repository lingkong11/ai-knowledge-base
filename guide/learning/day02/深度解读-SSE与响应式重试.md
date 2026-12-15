# 深度解读 · SSE 流式输出与响应式重试

> 本文是 Day2 的原理补充。要求：**基于真实源码**解读，不凭记忆编造。
> 源码来源：本地依赖包 `E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/spring-ai-alibaba-dashscope-2.1.0.1-sources.jar`，解包后逐行阅读。
> 版本：Spring AI Alibaba 2.1.0.1 / Spring AI 2.1.0 / Spring Framework 7.1.0 / Boot 4.2.0 / Reactor 3.9.0 / Java 17
> 核验日期：2026-12-15

---

## 一、流式到底是什么（先建立直觉）

Day1 的 `call()` 像"点一份套餐，厨房全做完一次性端上来"——你盯着空桌子等，直到整段回答生成完。
Day2 的 `stream()` 像"吃火锅，涮好一片上一片"——模型边生成边推，你第一个字立刻就能看到。

技术上，非流式是一个 `String` 响应；流式是一根 **`Flux<String>` 水管**，模型每生成一个 token 就往管子里放一个元素，客户端逐个接收。

**为什么要流式？** 大模型生成一整段可能要几秒到几十秒。非流式让用户盯着空白等；流式首字延迟（TTFB）极低，体验上"立刻有反应"，还能随时取消。

---

## 二、SSE 是什么，为什么选它

**SSE（Server-Sent Events）** 是 HTML5 标准：服务端单向往浏览器推数据，基于普通 HTTP 长连接，响应头 `Content-Type: text/event-stream`，每帧格式：

```
data: 你\n\n
data: 好\n\n
```

对比其他方案：

| 方案 | 方向 | 复杂度 | 适合 LLM 逐字输出？ |
|---|---|---|---|
| 普通 HTTP | 请求-响应 | 低 | ❌ 只能等全部生成完 |
| **SSE** | 服务端→客户端单向 | **低** | ✅ **天生就是干这个的** |
| WebSocket | 双向 | 高 | ⚠️ 能但杀鸡用牛刀（LLM 不需要客户端实时推） |
| 轮询 | 客户端反复问 | 中 | ❌ 浪费请求、延迟高 |

SSE 的优势：**轻量**（复用 HTTP）、**自动重连**（浏览器原生 `EventSource`）、**按帧到达**。LLM 输出是单向流，SSE 是最合适的协议。

**Spring 里怎么用**：Controller 方法返回 `Flux<String>` 并声明 `produces = MediaType.TEXT_EVENT_STREAM_VALUE`，Spring 自动把每个元素包成 `data: xxx\n\n` 一帧。

---

## 三、`stream("问题")` 一路发生了什么（核心源码链路）

`javap` 核验结论：**2.1.0 没有 `stream(String)` 便捷方法**，只有 `stream(Prompt)` 返回 `Flux<ChatResponse>`。下面是源码逐层链路：

```
stream(Prompt)                       DashScopeChatModel.java:203-207
  └ buildRequestPrompt()             （塞进 defaultOptions）
  └ internalStream()                 :210-243
       ├ withStreamDefaults()        :244-248   （自动开 incrementalOutput=true）
       ├ createRequest()             :399-...   （Prompt → 百炼请求）
       ├ dashscopeApi.chatCompletionStreamDeltas()  ← 真发流式 HTTP
       │    └ webClient.post().header(HEADER_SSE, ENABLED)
       │         .bodyToFlux(String.class)   DashScopeApi.java:315-355
       │         .takeUntil(SSE_DONE_PREDICATE)  （遇 [DONE] 停止）
       ├ chunkToChatCompletion()     （每帧 JSON → ChatCompletion）
       └ toChatResponse()            :258-...   （→ 标准 ChatResponse）
  └ 业务层 .map(resp -> resp.getResult().getOutput().getText())  （取文本片段）
```

### 3.1 入口 `stream()`（`:203-207`）

```java
public Flux<ChatResponse> stream(Prompt prompt) {
    Assert.notNull(prompt, "Prompt must not be null");
    Assert.isTrue(!CollectionUtils.isEmpty(prompt.getInstructions()), "Prompt messages must not be empty");
    Prompt requestPrompt = buildRequestPrompt(prompt);
    return this.internalStream(requestPrompt, null);
}
```

和 Day1 的 `call()` 结构几乎一样（校验 → 补 options → 交给内部方法），区别是返回 `Flux` 而非单个 `ChatResponse`。

### 3.2 自动开启增量输出 `withStreamDefaults()`（`:244-248`）

```java
private Prompt withStreamDefaults(Prompt prompt) {
    if (prompt.getOptions() instanceof DashScopeChatOptions options && options.getIncrementalOutput() == null) {
        return new Prompt(prompt.getInstructions(), options.mutate().incrementalOutput(true).build());
    }
    return prompt;
}
```

**设计要点**：流式模式下，如果没显式设 `incrementalOutput`，框架自动帮你设成 `true`——告诉服务端"逐 token 返回增量"，而不是等全文生成完再一次性给。这就是"流式"生效的开关。Demo 里显式写出来是为了让你看见它。

### 3.3 真正发流式请求 `chatCompletionStreamDeltas()`（DashScopeApi.java:315-355）

```java
var data = this.webClient.post()
        .uri(chatCompletionUri)
        .headers(headers -> {
            ...
            headers.add(HEADER_SSE, ENABLED);   // 关键：告诉服务端我要 SSE 流
            addDefaultHeadersIfMissing(headers); // Bearer apiKey 在这里加
        })
        .body(Mono.just(chatRequest), ...)
        .retrieve()
        .bodyToFlux(String.class);              // 关键：按帧接收，不是 toEntity
var chunks = Flux.defer(() -> ...
        data.takeUntil(SSE_DONE_PREDICATE)       // 遇到结束帧 [DONE] 就停
            .filter(SSE_DONE_PREDICATE.negate())
            .map(content -> jsonHelper.fromJson(content, ChatCompletionChunk.class)) ...);
```

**两个关键点**：

1. **`headers.add(HEADER_SSE, ENABLED)`**：请求头带 SSE 标识，百炼才会切到流式协议。
2. **`bodyToFlux(String.class)` + `takeUntil(SSE_DONE_PREDICATE)`**：响应是一帧帧的字符串（每帧是一个 SSE data），逐帧解析成 `ChatCompletionChunk`，直到遇到结束标记。对比 Day1 非流式的 `.toEntity(ChatCompletion.class)`（一次拿完整对象）——这就是流式与非流式的本质分水岭。

**一句话**：你没写一行 SSE 解析代码，框架帮你做了加请求头、按帧拆包、JSON 反序列化、识别结束帧、异常帧转 `DashScopeException`。

---

## 四、最关键的坑：为什么流式重试不能用 `RetryTemplate`

这是 Day2 实测踩出的最有价值的坑，值得单独讲透。

### 4.1 现象

最初在 Controller 里这样写（模仿 Day1 的同步重试）：

```java
// ❌ 错误示范
return retryTemplate.execute(() -> llmClient.stream(question));
```

日志显示：**每次请求只订阅了 1 次流**，前 2 次失败直接返回 500，重试根本没发生。

### 4.2 根因：冷流 + 订阅时机

`Flux` 是**冷流（cold stream）**——不订阅就不执行。`llClient.stream(question)` 返回的只是一个"流的对象"（一份配方），此时：

- `RetryTemplate.execute()` 拿到的就是这个对象本身，**没有异常抛出**；
- 真正的异常（Mock 的 `Flux.error`）要等 **HTTP 层订阅这个 Flux 时**才发出；
- 那时早已脱离 `RetryTemplate.execute()` 的作用域——它只包住"创建流对象"这一步，包不到"流被调用（订阅）"这一步。

所以用 `RetryTemplate` 重试一个冷流，等于"重试了把配方递出去这个动作"，配方本身坏不坏它不管。而且 `RetryTemplate.execute` 还抛受检的 `RetryException`，得额外捕获——又多一层麻烦。

### 4.3 正确做法：Reactor 的 `retryWhen`

重试必须作用于**流本身**，重试时重新订阅：

```java
// ✅ 正确
Retry retry = Retry.backoff(4, Duration.ofMillis(200))
        .maxBackoff(Duration.ofSeconds(2))
        .jitter(0.5)
        .filter(t -> t instanceof IllegalStateException);

return llmClient.stream(question)
        .timeout(Duration.ofSeconds(30))
        .retryWhen(retry);
```

`retryWhen` 是 Flux 操作符，它在**订阅链**上工作：流出错时，它按策略重新订阅上游（`llmClient.stream` 被重新调用），这才是真正的重试。API 经 `javap` 核验（`reactor.util.retry.Retry`）：

- `Retry.backoff(long maxAttempts, Duration minBackoff)` —— 指数退避工厂
- `.maxBackoff(Duration)` —— 退避上限
- `.jitter(double)` —— 抖动系数（0~1）
- `.filter(Predicate<Throwable>)` —— 只重试匹配的异常
- `.doBeforeRetry(signal -> ...)` —— 重试前回调，`signal.totalRetries()` 取已重试次数（可观测）

### 4.4 两种重试机制对比（面试高频）

| 维度 | Spring `RetryTemplate` | Reactor `retryWhen` |
|---|---|---|
| 适用对象 | **同步调用**（返回单个值，如 Day1 的 `call()`） | **响应式流**（返回 `Flux`/`Mono`，如 Day2 的 `stream()`） |
| 重试时机 | 方法调用当场抛异常就重试 | 流**订阅时**出错才重试，会重新订阅上游 |
| Spring 7.1 写法 | `RetryPolicy.builder().maxRetries().delay().multiplier().build()` + `new RetryTemplate(policy)` | `Retry.backoff(n, minBackoff).maxBackoff().jitter()` |
| 异常类型 | 抛受检 `RetryException`，需捕获 | 作为流错误信号传播，不抛受检异常 |
| 本例适用性 | ❌ 对冷流无效 | ✅ 流式唯一正确选择 |

**记忆口诀**：**同步用 `RetryTemplate`，流式用 `retryWhen`；冷流不订阅不报错，重试必须作用在订阅链。**

---

## 五、指数退避 + 抖动的机理（参数四件套）

### 5.1 作用（What）

失败后不立即重试，而是等一小段时间，且**每次等待时间翻倍**，再加一点随机抖动。

### 5.2 原理（How）

第 n 次重试的等待时间 ≈ `min(minBackoff × 2^(n-1), maxBackoff) × (1 ± jitter)`。

本例 `backoff(4, 200ms).maxBackoff(2s).jitter(0.5)`：

| 重试次数 | 基础退避 | 加抖动后区间 |
|---|---|---|
| 第 1 次 | 200ms | 100~300ms |
| 第 2 次 | 400ms | 200~600ms |
| 第 3 次 | 800ms | 400~1200ms |
| 第 4 次 | 1600ms | 800~2400ms（超 2s 被 maxBackoff 截断） |

### 5.3 为什么这样设计

- **指数增长**：给服务端恢复时间，避免"失败→立刻重试→又失败"的死亡螺旋。
- **上限 maxBackoff**：防止退避时间无限膨胀。
- **抖动 jitter**：多个客户端同时失败时，随机化各自的等待时间，避免它们在同一毫秒一起重试形成"重试风暴"（thundering herd）。

### 5.4 使用场景

| 场景 | 退避策略 |
|---|---|
| LLM API 偶发 429/5xx | 指数退避 + 抖动（本例） |
| 业务参数错误/鉴权失败 | **不要重试**（`.filter` 排除），重试也没用 |
| 网络抖动 | `fixedDelay` 固定间隔也可 |
| 必须限次 | `maxAttempts` 严格控制，避免无限重试 |

---

## 六、面试怎么讲（30 秒版本）

> "流式输出我用 SSE，Controller 返回 `Flux<String>` 并声明 `text/event-stream`，Spring 把每个元素包成 `data:` 帧推给客户端。底层 Spring AI Alibaba 的 `DashScopeChatModel.stream()` 返回 `Flux<ChatResponse>`，我 map 出文本；框架内部用 WebClient 带 SSE 请求头、按帧解析、遇到 [DONE] 停止。韧性上加了超时和指数退避重试——这里有个关键坑：流式重试不能用 Spring 的 `RetryTemplate`，因为 Flux 是冷流，异常在订阅时才发出，`RetryTemplate` 包不到订阅阶段；必须用 Reactor 的 `retryWhen(Retry.backoff())`，它作用于订阅链，重试时重新订阅。退避间隔指数增长再加抖动，防止重试风暴。"

---

## 七、对应到"工程能力"的取值点

- **能讲清流式与非流式的源码分水岭**：`toEntity()` vs `bodyToFlux()` + SSE 请求头。
- **理解冷流语义**：这是从"会调 API"到"懂响应式编程"的关键一跳，后面 RAG/Agent 的异步编排都依赖它。
- **能区分两种重试并解释为什么选错会失效**：这是"踩过坑、有实证"的证据，比背概念强。

---

## 八、证据索引（可复查）

| 结论 | 文件:行号 |
|---|---|
| `stream(Prompt)` 返回 `Flux<ChatResponse>`（无 stream(String)） | javap `ChatModel` / `DashScopeChatModel` |
| stream 入口 | `DashScopeChatModel.java:203-207` |
| internalStream 主链路 | `DashScopeChatModel.java:210-243` |
| 自动开启 incrementalOutput | `DashScopeChatModel.java:244-248` |
| 真发流式 HTTP（SSE 请求头 + bodyToFlux + takeUntil） | `DashScopeApi.java:315-355` |
| 多模态/工具调用的 chunk 合并 | `DashScopeApi.java:280-295` |
| `Retry.backoff` 及 `RetryBackoffSpec` 方法 | javap `reactor.util.retry.Retry` / `RetryBackoffSpec` |
| `RetryPolicy.builder()`（Spring 7.1 新写法） | javap `org.springframework.core.retry.RetryPolicy$Builder` |
| `Retryable.execute()` 无参 / `RetryException` 受检 | javap `Retryable` / `RetryTemplate` |
