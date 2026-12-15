# Day 2 · SSE 流式输出 + 超时 + 指数退避重试

> 学习路线：第 1 周 · RAG 基础 的第 2 天
> 任务原文：`F:/WorkBuddy/转型-Agent方向/AI 应用开发.md` —— "加 SSE 流式输出；超时 + 指数退避重试；`curl -N` 验证逐 Token 推送"，产出：**流式链路**
> 前置：Day1 的 `LlmClient` 抽象（接口 + 工厂 + Mock/DashScope 两实现）
> 状态：**实测编译通过 + 运行成功，逐 token 推送与指数退避重试均已亲眼验证**（2026-12-15）

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| README.md（本文） | 一步步敲出流式 Demo，跑通看效果 | 动手主线 |
| [深度解读-SSE与响应式重试.md](深度解读-SSE与响应式重试.md) | SSE 原理 + Flux 源码链路 + 两种重试机制对比 + 指数退避机理 | 原理深挖 |

> **每日文档规范**：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

---

## 今天要拿到什么

1. **流式链路**：从"问一句等一整段"升级为"边生成边推送"——像 ChatGPT 那样一个字一个字蹦出来。
2. **SSE 接口**：用标准 `text/event-stream` 协议把 token 推给浏览器/curl，能用 `curl -N` 看到逐字到达。
3. **韧性**：超时保护（不无限等）+ 指数退避重试（瞬时故障自动恢复，且退避间隔逐次翻倍）。

这三样是后续 RAG/Agent 的实时交互基础。Day1 的"非流式 `call()`"保留，今天新增"流式 `stream()`"，两条腿走路。

---

## 前置检查（1 分钟）

```bash
java -version    # 17.x
mvn -version     # 3.9.x
```

本机：Java 17.0.10，Maven 3.9.6，JDK `D:/Install/JDK17`，本地仓库 `E:/repo`。确认 Day1 代码能编译。

---

## 目录结构（今天要敲出来的东西）

```
day02-demo/
├── pom.xml
└── src/main/
    ├── java/com/example/day02/
    │   ├── StreamLlmClient.java       # 流式接口：新增的"遥控器按钮"
    │   ├── MockStreamClient.java      # 本地模拟：逐字推送 + 故意失败2次演示重试
    │   ├── DashScopeStreamClient.java # 真实通义千问流式实现
    │   ├── StreamConfig.java          # 工厂 + RetryTemplate(同步重试示例)
    │   ├── StreamController.java      # SSE 接口 + 响应式重试(核心)
    │   └── Day02Application.java      # 启动 + 提示
    └── resources/
        └── application.yml
```

> 说明：教学 Demo 用独立目录 `com.example.day02`；如果你像 Day1 那样直接集成进主工程 `server/.../chat/`，包名换成 `com.ai.kb.chat` 即可，逻辑完全一致。

---

## Step 1 · pom.xml —— 原料清单

在 Day1 的 pom 基础上，**只需加一个 `spring-boot-starter-web`**（SSE 接口需要 web 容器）。三个 BOM 依旧齐全，缺一不可。

```xml
<dependencies>
    <!-- SSE 接口需要 web 容器（Day1 只有 starter，这里必须加 web） -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-web</artifactId>
    </dependency>
    <!-- 纯库，不用 starter（Boot 4.x 自动配置有坑，见 Day1） -->
    <dependency>
        <groupId>com.alibaba.cloud.ai</groupId>
        <artifactId>spring-ai-alibaba-dashscope</artifactId>
    </dependency>
</dependencies>
```

三个 BOM（`spring-ai-bom` / `spring-ai-alibaba-bom` / `spring-ai-alibaba-extensions-bom`）和 parent 版本与 Day1 完全相同，直接复制 Day1 的 pom 再补上 web 依赖即可。

**关键点**：`reactor-core`（`Flux`）不用单独加——`spring-ai-alibaba-dashscope` 会传递依赖带进来（本机是 3.9.0）。

---

## Step 2 · StreamLlmClient.java —— 给遥控器加一个"流式按钮"

```java
package com.example.day02;

import reactor.core.publisher.Flux;

/**
 * 流式遥控器：问一句，拿到一段"逐 token 推送"的回答流。
 */
public interface StreamLlmClient {

    /** 流式提问：返回的 Flux 每发射一个元素就是一个 token/片段 */
    Flux<String> stream(String userMessage);

    /** 当前供应商，方便日志观察 */
    String provider();
}
```

**一句话理解**：Day1 的 `chat()` 是"点一次餐，等一整份上齐"；今天的 `stream()` 是"点一次餐，做好一道上一道"。返回值从 `String` 变成 `Flux<String>`——`Flux` 是一根"水管"，数据一个个流过来，而不是一整块砸过来。

> 延续 Day1 的抽象原则：业务代码（Controller）只认识 `StreamLlmClient` 接口，不关心背后是 Mock 还是真模型。

---

## Step 3 · MockStreamClient.java —— 先做个会"蹦字"的假遥控器

```java
package com.example.day02;

import reactor.core.publisher.Flux;
import java.time.Duration;
import java.util.List;

public class MockStreamClient implements StreamLlmClient {

    private static final String ANSWER = "你好我是通义千问很高兴为你服务";
    private int callCount = 0;

    @Override
    public Flux<String> stream(String userMessage) {
        // 用 defer 让"第几次调用"在每次订阅(含重试)时才计算，才能观察到重试计数
        return Flux.defer(() -> {
            callCount++;
            System.out.println("[mock] 第 " + callCount + " 次订阅流");

            // 前 2 次故意失败，第 3 次成功 —— 用来观察指数退避重试
            if (callCount <= 2) {
                return Flux.error(new IllegalStateException("模拟服务端瞬时故障 #" + callCount));
            }

            List<String> tokens = ANSWER.chars()
                    .mapToObj(c -> String.valueOf((char) c))
                    .toList();
            return Flux.fromIterable(tokens).delayElements(Duration.ofMillis(200));
        });
    }

    @Override
    public String provider() { return "mock-stream"; }
}
```

**三个关键点**（都是实测踩出来的）：

1. **`Flux.defer` 包裹**：让 `callCount++` 在每次**订阅**时才执行。因为流是"冷流"——不订阅不执行。如果不用 `defer`，计数在 `stream()` 调用时就固定了，重试时看不到次数变化。
2. **前 2 次故意失败**：这样一次请求就能观察到"失败→重试→失败→重试→成功"的完整过程。
3. **`delayElements(200ms)`**：每个 token 间隔 200ms 推送，模拟真人打字的节奏，方便你用眼睛/时间戳看到"逐字到达"。

> ⚠️ **不要给这个类加 `@Component`**：它和工厂里的 `@Bean` 会造成"两个 bean 冲突"（实测踩过，见文末排错复盘）。实现类的选择权归工厂。

---

## Step 4 · DashScopeStreamClient.java —— 接真模型的流式遥控器

```java
package com.example.day02;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.core.retry.RetryTemplate;
import reactor.core.publisher.Flux;

public class DashScopeStreamClient implements StreamLlmClient {

    private final DashScopeChatModel chatModel;

    public DashScopeStreamClient(String apiKey, String model, Double temperature, RetryTemplate retryTemplate) {
        DashScopeApi api = DashScopeApi.builder().apiKey(apiKey).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(model)
                .temperature(temperature)
                .incrementalOutput(true)   // 关键：开启增量输出，才能逐 token 返回
                .build();
        this.chatModel = new DashScopeChatModel(api, options,
                ToolCallingManager.builder().build(), retryTemplate, ObservationRegistry.NOOP);
    }

    @Override
    public Flux<String> stream(String userMessage) {
        // stream(Prompt) 返回 Flux<ChatResponse>，需自行 .map 取文本片段
        return chatModel.stream(new Prompt(userMessage))
                .map(resp -> resp.getResult() != null && resp.getResult().getOutput() != null
                        ? resp.getResult().getOutput().getText() : "")
                .filter(text -> text != null && !text.isEmpty());
    }

    @Override
    public String provider() { return "dashscope-stream"; }
}
```

**关键点**：

- **没有 `stream(String)` 便捷方法**：`javap` 核验确认，`ChatModel` / `DashScopeChatModel` 只有 `stream(Prompt)`，返回 `Flux<ChatResponse>`（不是 `Flux<String>`）。所以要自己 `.map` 取 `getResult().getOutput().getText()`。别信老教程写的 `stream(String)` 返回 `Flux<String>`。
- **`incrementalOutput(true)`**：源码 `DashScopeChatModel.withStreamDefaults()`（`:244-248`）会自动帮你设这个，但显式写出来更清楚——它告诉服务端"我要增量输出（逐 token），不是等全部生成完再给"。
- 构造器的 5 个参数与 Day1 一致（已用 `javap` 核验签名）。

> **想彻底搞懂流式链路？** 移步 [深度解读-SSE与响应式重试.md](深度解读-SSE与响应式重试.md)：逐行拆了 `stream()` → `internalStream()` → `chatCompletionStreamDeltas()` 的源码链路，以及为什么流式重试必须用 Reactor 的 `retryWhen` 而不是 Spring 的 `RetryTemplate`。

---

## Step 5 · StreamConfig.java —— 按配置换电池 + 同步重试策略

```java
package com.example.day02;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import java.time.Duration;

@Configuration
public class StreamConfig {

    @Value("${llm.provider:mock}")   private String provider;
    @Value("${llm.api.key:}")        private String apiKey;
    @Value("${llm.model:qwen-plus}") private String model;
    @Value("${llm.temperature:0.8}") private Double temperature;

    @Bean
    public RetryTemplate retryTemplate() {
        RetryPolicy policy = RetryPolicy.builder()
                .maxRetries(4)
                .delay(Duration.ofMillis(200))
                .multiplier(2.0)
                .maxDelay(Duration.ofSeconds(2))
                .timeout(Duration.ofSeconds(30))
                .build();
        return new RetryTemplate(policy);
    }

    @Bean
    public StreamLlmClient streamLlmClient(RetryTemplate retryTemplate) {
        if ("dashscope".equalsIgnoreCase(provider)) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("provider=dashscope 时必须配置 llm.api.key");
            }
            return new DashScopeStreamClient(apiKey, model, temperature, retryTemplate);
        }
        return new MockStreamClient();
    }
}
```

**一句话理解**：工厂延续 Day1 套路——`llm.provider` 一个开关切换 Mock / DashScope。`RetryTemplate` 这里给 DashScopeChatModel 构造器用（框架内部对同步调用重试）。

**注意 Spring Framework 7.1 的新写法**：`RetryPolicy.builder().maxRetries().delay().multiplier().maxDelay().timeout().build()`，再 `new RetryTemplate(policy)`。老教程的 `RetryTemplate.builder()` 在这个版本**不存在**（`javap` 核验过）。

---

## Step 6 · StreamController.java —— SSE 接口 + 响应式重试（核心）

```java
package com.example.day02;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.util.retry.Retry;
import java.time.Duration;

@RestController
@RequestMapping("/llm")
public class StreamController {

    private final StreamLlmClient llmClient;

    public StreamController(StreamLlmClient llmClient) {
        this.llmClient = llmClient;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam String question) {
        System.out.println("收到流式问题：" + question + "，供应商：" + llmClient.provider());

        Retry retry = Retry.backoff(4, Duration.ofMillis(200))
                .maxBackoff(Duration.ofSeconds(2))
                .jitter(0.5)
                .filter(t -> t instanceof IllegalStateException)
                .doBeforeRetry(sig -> System.out.println(
                        "[retry] 第 " + sig.totalRetries() + " 次重试，原因：" + sig.failure().getMessage()));

        return llmClient.stream(question)
                .timeout(Duration.ofSeconds(30))
                .retryWhen(retry);
    }
}
```

**这是今天最核心的 5 行，逐点讲**：

1. **`produces = TEXT_EVENT_STREAM_VALUE`**：告诉 Spring 用 SSE 协议输出——每个 `Flux` 元素被包成 `data: xxx\n\n` 一帧发过去。浏览器用 `EventSource`、命令行用 `curl -N` 都能按帧接收。
2. **`Retry.backoff(4, 200ms)`**：最多重试 4 次，首次退避 200ms，之后指数增长（200→400→800→1600ms），`maxBackoff(2s)` 封顶。`jitter(0.5)` 加随机抖动，避免多个客户端同时重试形成"重试风暴"。
3. **`.filter(t -> t instanceof IllegalStateException)`**：只对这类瞬时故障重试。业务逻辑错误（如参数校验失败）不该重试——重试要挑异常类型。
4. **`.doBeforeRetry(...)`**：每次重试前打印日志，这样你能**亲眼看到**重试发生了（`sig.totalRetries()` 是已重试次数）。
5. **`.timeout(30s)`**：整体超时保护——30 秒没数据就失败，不会无限挂住。

> 🔑 **为什么这里不能用 `RetryTemplate`？** 这是今天最重要的坑，实测踩过：`RetryTemplate` 包的是"创建流对象"这一步，但流是冷流，异常在**订阅时**才发出，那时已脱离 `RetryTemplate` 作用域——重试根本不触发。流式重试必须用 Reactor 的 `retryWhen`，它作用于流本身，重试时会重新订阅。详见深度解读。

---

## Step 7 · application.yml + 启动类

application.yml（与 Day1 一致，默认 mock）：

```yaml
llm:
  provider: ${LLM_PROVIDER:mock}
  api:
    key: ${LLM_API_KEY:}
  model: ${LLM_MODEL:qwen-plus}
  temperature: ${LLM_TEMPERATURE:0.8}
```

Day02Application.java：

```java
package com.example.day02;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Day02Application {
    public static void main(String[] args) {
        SpringApplication.run(Day02Application.class, args);
    }

    @Bean
    CommandLineRunner demo(StreamLlmClient llmClient) {
        return args -> {
            System.out.println("========== Day 2 流式组件已就绪 ==========");
            System.out.println("供应商：" + llmClient.provider());
            System.out.println("验证命令：curl -N \"http://localhost:8080/llm/stream?question=你好\"");
        };
    }
}
```

**API Key 安全提醒**：不要把 Key 写进 yml！用环境变量注入（`LLM_API_KEY`）。想切真实模型时再设 `LLM_PROVIDER=dashscope`。

---

## Step 8 · 编译运行，用 curl -N 看效果

```bash
# 编译（用本地仓库加速）
mvn -Dmaven.repo.local=E:/repo package -DskipTests

# 启动
java -jar target/day02-demo-0.0.1-SNAPSHOT.jar
```

另开一个终端，用 `curl -N`（`-N` = 不缓冲，收到即显示）请求：

```bash
curl -N "http://localhost:8080/llm/stream?question=你好"
```

**预期输出 1 —— 浏览器/curl 端**（`data:` 一帧帧到达）：

```
data: 你
data: 好
data: 我
data: 是
data: 通
data: 义
data: 千
data: 问
data: 很
data: 高
data: 兴
data: 为
data: 你
data: 服
data: 务
```

**预期输出 2 —— 服务端日志**（同一次请求里，重试 2 次后成功）：

```
收到流式问题：你好，供应商：mock-stream
[mock] 第 1 次订阅流
[retry] 第 0 次重试，原因：模拟服务端瞬时故障 #1
[mock] 第 2 次订阅流
[retry] 第 1 次重试，原因：模拟服务端瞬时故障 #2
[mock] 第 3 次订阅流
```

看到 `data:` 逐字蹦出 + 重试日志，说明**流式链路 + 指数退避重试**都跑通了。可以用带时间戳的命令直观看到 token 间隔：

```bash
curl -sN "http://localhost:8080/llm/stream?question=你好" | while read -r line; do
  echo "[$(date +%T)] $line"
done
```

---

## 排错复盘（实测踩过的 3 个坑）

### 坑 1：`stream(String)` 不存在 / 返回类型不对
老教程写 `Flux<String> stream(String)`，但 2.1.0 的 `javap` 核验结果是 `stream(Prompt)` 返回 `Flux<ChatResponse>`。**解法**：自己 `.map` 取文本。

### 坑 2：两个 bean 冲突，启动失败
给 `MockStreamClient` 加了 `@Component`，工厂里又有 `@Bean streamLlmClient`，Spring 报 `expected single matching bean but found 2`。**解法**：实现类不加 `@Component`，选择权只归工厂（延续 Day1 抽象原则）。

### 坑 3：`RetryTemplate` 对流式无效（最隐蔽）
最初把 `retryTemplate.execute(() -> llmClient.stream(q))` 包在 Controller 里，重试不生效——日志显示每次请求只订阅 1 次。因为流是冷流，`Flux.error` 的异常在**订阅时**才发出，不在 `execute()` 作用域内；而且 `RetryException` 是受检异常还得捕获。**解法**：改用 `.retryWhen(Retry.backoff(...))`。这个坑是今天最有价值的工程认知。

---

## 核心结论（面试能讲的）

- **流式 vs 非流式**：`call()` 返回完整 `String`（等全部生成），`stream()` 返回 `Flux<ChatResponse>`（逐 token 推送）；底层分别是 `chatCompletionEntity` 和 `chatCompletionStreamDeltas` 两个 API。
- **SSE**：标准 `text/event-stream`，每帧 `data: xxx\n\n`，单向推送、自动重连，适合 LLM 逐字输出；比 WebSocket 轻量。
- **冷流与订阅**：`Flux` 是冷的，不订阅不执行——这是理解重试为何要用 `retryWhen` 的关键。
- **两种重试**：同步调用用 Spring `RetryTemplate`（Spring 7.1 写法 `RetryPolicy.builder()`）；响应式流用 Reactor `retryWhen(Retry.backoff())`。搞混了重试就不生效。
- **指数退避 + 抖动**：间隔逐次翻倍并加随机抖动，既给服务端恢复时间，又避免重试风暴。
- **超时**：`.timeout()` 兜底，防止流挂死。

---

## 验收清单

- [ ] pom.xml 能编译通过（`mvn package` 成功）
- [ ] mock 模式下 `curl -N` 看到 `data:` 逐字推送（带时间戳能看到间隔）
- [ ] 服务端日志看到"第1、2次失败 → 2次重试 → 第3次成功"
- [ ] 能说清为什么流式重试不能用 `RetryTemplate`、要用 `retryWhen`
- [ ] （进阶，待你的 Key）切到 dashscope 真实模型，看到真模型逐字输出
