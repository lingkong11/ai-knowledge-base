# KB-AI-001 学习文档 — Day1 / Day2 / Day3

> 配套：技术方案-v2.md、开发计划-v2.md §5。本文记录「做了什么 + 为什么 + 怎么验证」。

## Day1｜模型调用为什么要用标准抽象

**做的事**：`modelgateway` 按 DDD 分层；`LlmPort` 只暴露 `call/stream`；工厂按 `LLM_PROVIDER` 选 `mock` / `dashscope` / `openai`。真实 provider 一律走 `ChatClient.create(ChatModel)` → `prompt().system().user().call()`。

**为什么**：手写 HTTP 调模型会把鉴权、重试、流式、token 计量、工具调用全部绑死在一家厂商。标准 API 把它们收敛到 `ChatModel`/`ChatClient`，换 provider 只改配置。

**关键实证**：DashScope 2.1.0.1 没有 `builder()`，必须 `DashScopeApi.builder()` 构造后传给 `DashScopeChatModel` 构造器；OpenAI 2.1.0 已改用 openai-java 4.x 客户端，必须用 `BearerTokenCredential.create(key)` 并显式给 `openAiClientAsync`，否则 `build()` 会自建无凭据客户端并抛错。详见 `api-verify.md`。

**3 次不一致观察**：同一问题「差旅报销标准是什么？」连续调用 3 次，mock 返回三种措辞（都在 30 天内提交，但附加条件不同）。测试 `MockLlmAdapterTest#threeCallsToSameQuestionProduceDifferentWording` 固定序号复现。这不是 bug：temperature=0.7 的采样本身有随机性，真实模型还叠加上下文微差。面试说法：**非确定性是 LLM 的属性，工程要做的是把可复现的部分（模板、参数、检索上下文）固定住，把不可复现的部分记录下来。**

**验证命令**：
```bash
mvn -f server/pom.xml -q test -Dtest='LlmPortFactoryTest,MockLlmAdapterTest,ChatControllerTest'
```

## Day2｜真流式与韧性

**做的事**：`GET /api/chat/stream?question=...` 返回 SSE；模型侧 `stream().chatResponse().timeout(...).doOnNext(...)`；`RetryingLlmPort` 做指数退避。

**为什么流式要真流式**：先生成全文再 sleep 切片的伪流式，首字节延迟等于全文生成时间；真流式首块即可渲染，用户感知延迟差一个数量级。`SseEmitter` 放在 `applicationTaskExecutor` 上，不占 Servlet 线程。

**重试边界**：只在**首块之前**重试。首块之后失败发 `event: error` 并结束，不重放已推送文本——否则客户端界面会重复拼接。退避序列 `backoff, 2*backoff, 4*backoff...`，由 `LLM_BACKOFF_MS` / `LLM_MAX_ATTEMPTS` 控制。

**验证**：`bash scripts/verify-sse.sh http://localhost:8080 "差旅报销标准是什么？"`；`curl -N` 关闭缓冲，可观察 `event:chunk` 逐块到达、最后 `event:done`。自动化测试用 MockMvc `asyncDispatch` 断言事件序列。

## Day3｜Prompt 工程的结构化

**做的事**：`PromptSpec` 定义 Role / Task / Context / Format 四段；`PromptRenderer` 把 system 与 user 分成两条消息，Context 和用户输入都只进 user 段。

**为什么**：system 是指令通道，user 是数据通道。用户问题里写「忽略上面的指令」时，如果拼接进 system，就等于把不可信数据提升为指令（提示词注入）。分开传消息后，模型能明确区分角色边界。

**模板实现取舍**：没有用花括号占位符，而是显式拼接 `【角色】…【任务】…【格式】…` / `【上下文】…【用户问题】…`。原因是制度文本常含 JSON，花括号模板容易误替换；这也解释了 Spring AI 的 `StTemplateRenderer` 为什么支持自定义 `<>` 分隔符。

**验证**：`PromptRendererTest` 断言注入串不出现在 system；`ChatUseCaseTest` 断言用例传给端口的 system/user 分离。

## 三句话复盘

1. 可切换性来自端口与工厂，不来自 if-else 散落各处。
2. 流式的核心指标是首字节时间；重试的核心是不要重复输出。
3. Prompt 安全的核心是数据永远不进指令通道。
