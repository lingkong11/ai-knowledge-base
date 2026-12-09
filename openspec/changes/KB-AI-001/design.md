# KB-AI-001 Design — 模型网关与 Prompt

## 1. 结构（DDD）

```
modelgateway/
  domain/          LlmRequest, LlmResponse, LlmChunk, TokenUsage,
                   LlmPort, LlmStreamSink, PromptRenderer, PromptSpec
  application/     ChatUseCase, RetryingLlmPort
  infrastructure/  LlmProperties, LlmPortFactory, SpringAiLlmAdapter,
                   MockLlmAdapter
  interfaces/      ChatController, ChatDtos
shared/infrastructure/  SecurityConfig（放行 /api/chat/**）
```

依赖方向：interfaces → application → domain ← infrastructure。domain 只依赖 JDK，端口是接口，新增 provider 只需加适配器并注册到工厂（开闭原则）。

## 2. 关键选型

| 决策 | 选择 | 理由 |
|---|---|---|
| 模型入口 | `ChatClient.create(ChatModel)` → `prompt().system().user().call()/stream()` | 标准 API，可替换、带 usage、可接 advisor |
| 领域端口流式签名 | 回调 `void stream(LlmRequest, LlmStreamSink)` | domain 保持 JDK-only；Reactor 只存在于 infrastructure |
| DashScope 构造 | `DashScopeApi.builder()` + `new DashScopeChatModel(api, options, manager, retry, registry)` | javap 实证无 builder() |
| OpenAI 构造 | `ClientOptions.builder().httpClient(SpringAiOpenAiHttpClient.builder().build()).apiKey(...).baseUrl(...)` + `new OpenAIClientImpl(...)` + `OpenAiChatModel.builder()` | 2.1.0 已改为 openai-java SDK 客户端 |
| 超时 | `Flux.timeout(Duration)`，仅 infrastructure | 首块迟迟不到即失败 |
| 重试 | application 装饰器 `RetryingLlmPort`，指数退避 `backoff * 2^(n-1)` | 可单测、无 Reactor 术语泄漏到业务 |
| 重试边界 | 首块前失败可重试；首块后失败不重试 | 避免客户端收到重复内容 |
| Mock | 固定答案序列，默认随机取样模拟采样不确定性；测试注入固定序列 | 无 key 也能演示与断言 |

## 3. 状态与错误

| 场景 | 行为 |
|---|---|
| provider 非 mock 但 key 为空 | 构造端口时抛 `IllegalStateException`，消息含 provider 名与配置键，不含密钥值 |
| 重试耗尽 | 抛最后一次异常；非流式 HTTP 500；SSE 发 `error` 事件后 complete |
| 流中途异常 | 发 `error` 事件，不重放已发送 chunk |
| 请求体缺少 question | Bean Validation 返回 400 |

## 4. 测试策略

- 领域层：`PromptRendererTest`（注入隔离）、`MockLlmAdapterTest`（3 次不一致观察）。
- 应用层：`RetryingLlmPortTest`（首块前重试 N 次、首块后不重试、退避次数）。
- 接口层：`ChatControllerTest`（非流式 JSON + SSE 事件序列，MockMvc asyncDispatch）。
- 工厂：`LlmPortFactoryTest`（3 provider 选择 + 缺 key 明示失败）。
- 关键 API 签名以 `KB-AI-000/api-verify.md` 与本 change `api-verify.md` 的 javap 输出为准。

## 5. 风险与回滚

- 风险：openai-java SDK 4.x API 与旧版差异大 → 已 javap 核验，编译期暴露。
- 风险：SseEmitter 与 Security 异步上下文 → MockMvc asyncDispatch 覆盖。
- 回滚：保留 `feat/KB-AI-001`；`git revert -m 1 <merge-commit>`。
