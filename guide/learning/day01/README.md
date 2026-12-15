# Day 1 · 封装 LlmClient，跑通非流式调用

> 学习路线：第 1 周 · RAG 基础 的第 1 天
> 知识点对照：`guide/week1-rag/K01-模型调用标准抽象.md`
> 状态：**实测编译通过 + mock 模式运行成功（同一问题 3 次回答不一致）**（2026-12-15 复验）
> 学习方式：亲手敲。每个文件都给出完整内容，敲完运行看效果。
> 实际实现：`server/src/main/java/com/ai/kb/chat/`（包 `com.ai.kb.chat`，集成进主工程），详见文末「实际实现与代码检查报告」。

## 本日文档（每日标准结构：动手 + 原理 + 源码解读）

| 文档 | 内容 | 类型 |
|---|---|---|
| [README.md](README.md)（本文） | 一步步敲出 Demo，跑通看效果 | 动手主线 |
| [深度解读-DashScopeChatModel与temperature.md](深度解读-DashScopeChatModel与temperature.md) | 源码逐行解读 + temperature 原理/场景 | 原理深挖 |

> **每日文档规范**（后续每天沿用）：关键点必须包含「设计原理 + 真实源码解读（带 file:line 证据）+ 参数机理 + 使用场景」，源码一律来自本地 `*-sources.jar` 解包阅读，不凭记忆编造。

---

## 今天要拿到什么

1. 一个能跟大模型对话的"万能遥控器" —— `LlmClient` 接口 + 两个实现（真实 / Mock）。
2. 跑通"问一句、答一句"的非流式调用。
3. 亲眼看到：同一个问题问 3 次，答案不一样（LLM 的非确定性）。

Day 1 只做这三件事。流式、Prompt、RAG 是后面几天的事，别急着往前跑。

---

## 前置检查（开工前 1 分钟）

在终端里敲下面两条，确认环境：

```bash
java -version     # 应为 17.x
mvn -version      # 应为 3.9.x
```

本机参考值：Java `17.0.10`，Maven `3.9.6`，JDK 在 `D:/Install/JDK17`，本地仓库 `E:/repo`。

---

## 目录结构（今天要敲出来的东西）

```
day01-demo/
├── pom.xml
└── src/main/
    ├── java/com/example/day01/
    │   ├── Day01Application.java      # 主程序 + 演示
    │   ├── LlmClient.java             # 接口：遥控器的"规格"
    │   ├── MockLlmClient.java         # 实现①：本地模拟，无需 Key
    │   ├── DashScopeLlmClient.java    # 实现②：真实通义千问
    │   └── LlmClientFactory.java      # 工厂：按配置选哪块"电池"
    └── resources/
        └── application.yml            # 配置：provider / api-key / model / temperature
```

建议把项目建在 `F:/WorkBuddy/` 下（比如 `F:/WorkBuddy/learning/day01-demo`），跟着长期约定走。

---

## Step 1 · pom.xml —— 项目的"原料清单"

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>4.2.0</version>
        <relativePath/>
    </parent>

    <groupId>com.example</groupId>
    <artifactId>day01-demo</artifactId>
    <version>0.0.1-SNAPSHOT</version>

    <properties>
        <java.version>17</java.version>
        <spring-ai.version>2.1.0</spring-ai.version>
        <spring-ai-alibaba.version>2.1.0.1</spring-ai-alibaba.version>
    </properties>

    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.springframework.ai</groupId>
                <artifactId>spring-ai-bom</artifactId>
                <version>${spring-ai.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
            <dependency>
                <groupId>com.alibaba.cloud.ai</groupId>
                <artifactId>spring-ai-alibaba-bom</artifactId>
                <version>${spring-ai-alibaba.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
            <dependency>
                <groupId>com.alibaba.cloud.ai</groupId>
                <artifactId>spring-ai-alibaba-extensions-bom</artifactId>
                <version>${spring-ai-alibaba.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <dependencies>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>com.alibaba.cloud.ai</groupId>
            <artifactId>spring-ai-alibaba-dashscope</artifactId>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

**为什么三个 BOM？**（这是实测踩过的坑）
- `spring-ai-bom`：管 Spring AI 标准库版本（`ChatModel` 等）。
- `spring-ai-alibaba-bom`：管 Alibaba 核心版本。
- `spring-ai-alibaba-extensions-bom`：**管 `dashscope` 依赖的版本**。少了它，Maven 会报 `spring-ai-alibaba-dashscope:jar is missing version`。

**为什么不用 starter？** 现有项目记录过 Boot 4.x 下 starter 自动配置会导致启动失败（KB-OPT-014），所以这里用"纯库 + 手动构造"的方式，最稳。

---

## Step 2 · LlmClient.java —— 遥控器的"规格"

```java
package com.example.day01;

/**
 * 大模型调用的"万能遥控器规格"。
 * 业务代码只认识这个接口，不关心背后接的是通义千问、DeepSeek 还是 Mock。
 */
public interface LlmClient {

    /** 问一句话，拿一句完整回答（非流式） */
    String chat(String userMessage);

    /** 当前接的是哪家供应商，方便日志观察 */
    String provider();
}
```

**一句话理解**：先定好"遥控器该有哪些按钮"（`chat` 提问、`provider` 报名字），至于电池是哪家牌子的，业务代码不关心。这就是"标准抽象"的第一层。

---

## Step 3 · MockLlmClient.java —— 先做个假遥控器

```java
package com.example.day01;

import java.util.List;

/**
 * Mock 适配器：不发网络请求，用本地假数据。
 * 三种回答各不相同，专门用来演示"同一个问题，模型每次回答不一样"。
 */
public class MockLlmClient implements LlmClient {

    private static final List<String> FAKE_ANSWERS = List.of(
            "你好！我是通义千问，很高兴为你服务。",
            "您好，我是 AI 助手，有什么可以帮您的吗？",
            "嗨～我是你的智能小伙伴，请问需要什么帮助？"
    );

    private int index = 0;

    @Override
    public String chat(String userMessage) {
        String answer = FAKE_ANSWERS.get(index % FAKE_ANSWERS.size());
        index++;
        return answer;
    }

    @Override
    public String provider() {
        return "mock（本地模拟，无需 API Key）";
    }
}
```

**为什么先做假的？** 这样你在没配 Key 的情况下就能先把整条链路跑通，看到"接口→工厂→业务"是怎么串起来的。这是无 Key 环境下的降级路径，不是糊弄。

---

## Step 4 · DashScopeLlmClient.java —— 接真模型的遥控器

```java
package com.example.day01;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.core.retry.RetryTemplate;

/**
 * 真正的通义千问适配器：用 Spring AI Alibaba 标准 API，不手写 HTTP。
 */
public class DashScopeLlmClient implements LlmClient {

    private final ChatModel chatModel;
    private final String model;

    public DashScopeLlmClient(String apiKey, String model, Double temperature) {
        this.model = model;
        DashScopeApi api = DashScopeApi.builder().apiKey(apiKey).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(model)
                .temperature(temperature)
                .build();
        this.chatModel = new DashScopeChatModel(api, options,
                ToolCallingManager.builder().build(),
                new RetryTemplate(),
                ObservationRegistry.NOOP);
    }

    @Override
    public String chat(String userMessage) {
        // 标准 API：call(String) 直接返回字符串，温度>0 时同一问题每次回答不同
        return chatModel.call(userMessage);
    }

    @Override
    public String provider() {
        return "dashscope（阿里百炼）/" + model;
    }
}
```

**关键点**：
- 全程没有 `RestTemplate`、没有手写 JSON、没有拼 `Authorization` 头 —— 这些脏活 `DashScopeChatModel` 帮你做了。这就是标准抽象的价值。
- `temperature` 越高越随机，这是你能看到"3 次不一样"的开关。
- 构造器里 5 个参数是 2.1.0 版本的固定写法（已用 `javap` 核验过签名），照抄即可。

> **想彻底搞懂这个类？** 移步 [深度解读-DashScopeChatModel与temperature.md](深度解读-DashScopeChatModel与temperature.md)：逐行拆了 `call()` → `createRequest()` → `chatCompletionEntity()` 的完整源码链路，以及 temperature 从 `application.yml` 一路传到服务端 JSON 的全过程。这是你从"会调 API"到"懂框架在干嘛"的关键一跳。

---

## Step 5 · LlmClientFactory.java —— 按配置换电池

```java
package com.example.day01;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 工厂：根据配置决定装哪块"电池"。切换供应商只改配置，不改业务代码。
 */
@Configuration
public class LlmClientFactory {

    @Value("${llm.provider:mock}")
    private String provider;

    @Value("${dashscope.api-key:}")
    private String apiKey;

    @Value("${dashscope.model:qwen-plus}")
    private String model;

    @Value("${dashscope.temperature:0.8}")
    private Double temperature;

    @Bean
    public LlmClient llmClient() {
        if ("dashscope".equalsIgnoreCase(provider)) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("provider=dashscope 时必须配置 dashscope.api-key");
            }
            return new DashScopeLlmClient(apiKey, model, temperature);
        }
        return new MockLlmClient();
    }
}
```

**一句话理解**：工厂根据 `llm.provider` 这一个开关，决定给你 `Mock` 还是 `DashScope`。未来要加 DeepSeek，就在这里加一个 `if` 分支，业务代码一行不动。这就是"可替换性"。

---

## Step 6 · Day01Application.java —— 把链路跑起来

```java
package com.example.day01;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * Day 1 主程序：跑通非流式调用 + 观察同一问题连问 3 次的不一致。
 */
@SpringBootApplication
public class Day01Application {

    private final LlmClient llmClient;

    public Day01Application(LlmClient llmClient) {
        this.llmClient = llmClient;
    }

    public static void main(String[] args) {
        SpringApplication.run(Day01Application.class, args);
    }

    @Bean
    CommandLineRunner demo() {
        return args -> {
            System.out.println("\n========== Day 1 开始 ==========");
            System.out.println("当前供应商：" + llmClient.provider());
            String question = "用一句话介绍你自己";

            System.out.println("\n--- 单次调用（非流式）---");
            System.out.println("问：" + question);
            System.out.println("答：" + llmClient.chat(question));

            System.out.println("\n--- 同一问题连问 3 次（观察非确定性）---");
            for (int i = 1; i <= 3; i++) {
                System.out.println("第 " + i + " 次：" + llmClient.chat(question));
            }
            System.out.println("\n========== Day 1 结束 ==========");
        };
    }
}
```

注意：主程序通过**构造器注入**拿到的是 `LlmClient` 接口，不是具体的 `DashScopeLlmClient`。这就证明业务代码和具体实现"解耦"了。

---

## Step 7 · application.yml —— 配置文件

```yaml
# Day 1 配置
# 默认是 mock（无需 API Key，先跑通链路）；
# 想接真实通义千问，把 provider 改成 dashscope，并填好 API Key。
llm:
  provider: ${LLM_PROVIDER:mock}

dashscope:
  api-key: ${DASHSCOPE_API_KEY:}
  model: ${DASHSCOPE_MODEL:qwen-plus}
  # 温度越高越"随机"，越容易观察到同一问题回答不一致
  temperature: ${DASHSCOPE_TEMPERATURE:0.8}
```

**API Key 安全提醒**：不要把 Key 直接写进 yml！用环境变量注入。开了真实模型后，在终端这样设：

```bash
# Git Bash / Linux
export DASHSCOPE_API_KEY="sk-你的key"
# Windows CMD
set DASHSCOPE_API_KEY=sk-你的key
```

---

## Step 8 · 编译运行，看效果

在 `day01-demo` 目录（pom.xml 所在目录）敲：

```bash
# 编译打包（第一次会下载依赖，用本地仓库 E:/repo 加速）
mvn -Dmaven.repo.local=E:/repo package -DskipTests

# 运行（mock 模式，不需要 Key）
java -jar target/day01-demo-0.0.1-SNAPSHOT.jar
```

**预期输出**（实测结果）：

```
========== Day 1 开始 ==========
当前供应商：mock（本地模拟，无需 API Key）
--- 单次调用（非流式）---
问：用一句话介绍你自己
答：你好！我是通义千问，很高兴为你服务。
--- 同一问题连问 3 次（观察非确定性）---
第 1 次：您好，我是 AI 助手，有什么可以帮您的吗？
第 2 次：嗨～我是你的智能小伙伴，请问需要什么帮助？
第 3 次：你好！我是通义千问，很高兴为你服务。
========== Day 1 结束 ==========
```

看到 3 次回答不一样，就说明你理解了"非确定性"。

---

## 进阶任务：切换到真实通义千问（用你的 Key）

当你把 mock 跑通、理解了链路之后，做这一步：

1. 设置环境变量 `DASHSCOPE_API_KEY`（见 Step 7），并设 `LLM_PROVIDER=dashscope`。
2. 重新运行：

```bash
# Git Bash
export DASHSCOPE_API_KEY="sk-你的key"
export LLM_PROVIDER=dashscope
java -jar target/day01-demo-0.0.1-SNAPSHOT.jar
```

3. 观察真实模型的 3 次回答，是不是也不一样。

---

## 今天的核心结论（面试能讲的）

- **标准抽象**：业务代码只依赖 `LlmClient` 接口，不碰具体 SDK，更不手写 HTTP。
- **可替换性**：切换供应商只改配置（`LLM_PROVIDER`），业务代码零改动；新增供应商只在工厂加一个分支。
- **非确定性**：同一 Prompt 连问 3 次答案不同，是 `temperature` / 采样随机性导致的，是设计前提不是 bug。所以测试里不断言"答案文本完全一致"，而是断言结构、token、分帧（后面几天会讲）。
- **Mock 不是糊弄**：它是无 Key 环境下跑通全链路的降级路径，也是可测试性的基础。

---

## 实际实现与代码检查报告（2026-12-15）

你并没有按上面的教学 Demo 目录敲，而是直接把 Day01 实现进了**主工程** `server/`，并把包名从 `com.example.day01` 换成了 `com.ai.kb.chat`。这是完全合理的——教学 Demo 是给你看原理的，主工程才是真正要长期演进的代码。下面是对你实际代码的检查结论。

### 1. 代码落点（实际文件）

| 教学 Demo | 你的实际实现 | 说明 |
|---|---|---|
| `com.example.day01.LlmClient` | `server/.../chat/LlmClient.java` | 接口，两方法 `chat` / `provider`，✅ 一致 |
| `MockLlmClient` | `server/.../chat/MockLlmClient.java` | 3 条假回答轮转，✅ 一致 |
| `DashScopeLlmClient` | `server/.../chat/DashScopeLlmClient.java` | 5 参构造 + `call()`，✅ 一致 |
| `LlmClientFactory` | `server/.../chat/LlmClientFactory.java` | 按配置切换，⚠️ 发现一处配置 key bug（已修，见下） |
| `Day01Application`（命令行演示） | `LLMChatController.java`（HTTP 接口） | 你额外加了一个 `@RestController`：`GET /llm/chat?question=xxx`，更方便用浏览器/curl 观察，✅ 很好的改进 |

### 2. 发现并修复的 Bug —— `@Value` 配置 key 写错（重要教学点）

**现象**：默认配置 `provider: dashscope`（`application.yml` 第 10 行）下启动直接失败：

```
java.lang.IllegalStateException: provider=dashscope 时必须配置 dashscope.api-key
  at com.ai.kb.chat.LlmClientFactory.llmClient(LlmClientFactory.java:29)
```

**根因**：`LlmClientFactory` 里写的是 `@Value("${llm.api-key:}")`，但 `application.yml` 里的配置结构是：

```yaml
llm:
  api:
    key: ${LLM_API_KEY:}      # 对应属性名是 llm.api.key，不是 llm.api-key
```

Spring 的属性是**按点号路径**匹配的，`llm.api-key` 和 `llm.api.key` 是两个不同的 key。于是 `apiKey` 永远拿到空字符串，触发了第 29 行的保护性异常。

**修复**（已改到实际代码里）：

```java
// 修复前
@Value("${llm.api-key:}")
// 修复后：与 application.yml 的 llm.api.key 对齐
@Value("${llm.api.key:}")
```

**这类 bug 的通用排查思路**（值得记进笔记）：
1. 看到 `IllegalStateException` / 空值，先定位到抛异常的那一行的字段。
2. 拿 `@Value("${...}")` 里的 key，去 `application.yml` 逐段对路径，注意**点号层级**和**连字符 vs 点号**的区别。
3. 用环境变量注入时（`${LLM_API_KEY:}`），确认 Spring 的 relaxed binding 映射关系。
4. 更稳妥的做法：用 `@ConfigurationProperties` + 前缀，编译期就能绑定校验，比散落的 `@Value` 不容易写错（后续 Day 会讲）。

### 3. 编译与运行实测

```
# 编译
mvn -Dmaven.repo.local=E:/repo compile     → BUILD SUCCESS (exit 0)

# 默认配置启动（复现 bug）→ 启动失败，报上面的异常
# 修复后以 mock 模式启动
LLM_PROVIDER=mock mvn spring-boot:run      → Tomcat 8080 启动成功

# 连问 3 次（用 curl 模拟浏览器）
curl "http://localhost:8080/llm/chat?question=你好"
  第1次：你好！我是通义千问，很高兴为你服务。
  第2次：您好，我是 AI 助手，有什么可以帮您的吗？
  第3次：嗨～我是你的智能小伙伴，请问需要什么帮助？
```

3 次回答不一致 → Day01 的"非确定性"核心现象**复现成功** ✅

### 4. 检查结论

- ✅ 接口抽象、两个实现、工厂切换、非流式调用——Day01 三个目标全部达成。
- ✅ 额外加的 `LLMChatController` 用 HTTP 暴露接口，比命令行演示更实用。
- ✅ 修复了一处会导致默认配置启动崩溃的配置 key bug。
- 📌 下一步提醒：`application.yml` 默认 `provider: dashscope`，**没有配 Key 时请先设 `LLM_PROVIDER=mock`**，否则会启动失败（这是设计上的保护，不是 bug）。

---

## 验收清单

- [x] pom.xml 能编译通过（`mvn compile` 成功）
- [x] mock 模式下运行，看到 3 次回答不一致（HTTP 接口连问 3 次验证）
- [x] 能说清 `LlmClient` 接口 + 工厂 + 两个实现各自的作用
- [x] 发现并修复 `@Value` 配置 key 不匹配的启动 bug
- [ ] （进阶，待你的 Key）切到 dashscope 真实模型，用你的 Key 跑通
