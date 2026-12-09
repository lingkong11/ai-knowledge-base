# KB-AI-001 API 核验补充（javap 实证）

> 命令模式：`javap -classpath "<E:\repo 下相关 jar，Windows 路径>" <class>`
> 环境：JDK 17.0.10 / Boot 4.2.0 / Spring AI 2.1.0 / SAA 2.1.0.1 / openai-java 4.101.0。

## 1. ChatClient 标准入口

```
ChatClient.create(ChatModel) -> ChatClient
ChatClient$ChatClientRequestSpec:
  system(String) / user(String) / call() / stream()
ChatClient$CallResponseSpec:
  String content() / ChatResponse chatResponse() / <T> T entity(Class<T>)
ChatClient$StreamResponseSpec:
  Flux<String> content() / Flux<ChatResponse> chatResponse()
```
**采纳**：`system().user().call().chatResponse()` 取文本与 usage；`stream().chatResponse().timeout(...).blockLast()` 保证异常同步抛出给重试装饰器。

## 2. DashScope

```
DashScopeApi.Builder: apiKey(String) / baseUrl(String) / build()
DashScopeChatModel(DashScopeApi, DashScopeChatOptions, ToolCallingManager,
                   org.springframework.core.retry.RetryTemplate, ObservationRegistry)
DashScopeChatOptions.Builder: model(String) / temperature(Double) / maxTokens(Integer)
```
注意 `RetryTemplate` 是 `org.springframework.core.retry`（Spring 7），不是 `org.springframework.retry`。

## 3. OpenAI 2.1.0（与旧版差异最大的坑）

```
OpenAiChatModel.builder(): Builder
Builder: openAiClient(OpenAIClient) / openAiClientAsync(OpenAIClientAsync) / options(...) / build()
ClientOptions.Builder: httpClient(HttpClient) / credential(Credential) / baseUrl(String)
BearerTokenCredential.create(String apiKey) -> Credential
OpenAIClient.async() -> OpenAIClientAsync
```
**实测失败**：只传 `apiKey()` 或只传 `.credential(...)` 并调用 `openAiClient(...)` 仍会在 `OpenAiChatModel.Builder.build()` 里走 `OpenAiSetup.setupAsyncClient()`，因无凭据抛 `IllegalStateException: At least one credential source must be specified`。修复：显式传 `.openAiClientAsync(client.async())`。

## 4. Token 计量

```
ChatResponse.getResult() -> Generation; getMetadata() -> ChatResponseMetadata
Generation.getOutput() -> AssistantMessage; AssistantMessage.getText()
ChatResponseMetadata.getUsage() -> Usage
Usage: getPromptTokens() / getCompletionTokens() / getTotalTokens()
```

## 5. 编译期踩坑

- record 里定义 `static LlmChunk done()` 与组件 `done()` 访问器同名，编译报错；改名为 `end()`。
- 空 `.env` 下 Spring 上下文必须可加载：真实 provider 仅在显式配置且 key 非空时构造。
