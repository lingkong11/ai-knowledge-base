# KB-AI-000 API 核验报告（javap 实证）

> 日期：2026-12-09 · 环境：JDK 17.0.10 / Maven 3.9.6 / 本地仓库 `E:\repo`
> 目的：证明标准 API 真实存在且签名已知，后续卡片禁止凭记忆硬写 builder。
> 命令：`javap -classpath <jars> <class>`（jars 位于 `E:/repo`，版本由 BOM 管理）

## 1. 依赖拉取结果

| 项 | 结果 |
|---|---|
| `mvn dependency:go-offline`（带 TLS 绕开参数） | exit 0 |
| `mvn -DskipTests compile` | exit 0 |
| 本地仓库 | `E:\repo`（非 `~/.m2`，因 Maven settings 自定义） |
| TLS 绕开参数 | `-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true`（代理证书问题，仅本地构建用） |

## 2. 关键类签名（javap 实证）

### 2.1 `org.springframework.ai.chat.client.ChatClient`（spring-ai-client-chat-2.1.0.jar）
```
public interface ChatClient {
  public static ChatClient create(ChatModel);
  public static ChatClient.Builder builder(ChatModel);
  public abstract ChatClient$ChatClientRequestSpec prompt();
  public abstract ChatClient$ChatClientRequestSpec prompt(String);
  public abstract ChatClient$ChatClientRequestSpec prompt(Prompt);
  public abstract ChatClient$Builder mutate();
}
```
嵌套响应 spec（jar 内实际类名）：
`ChatClient$CallResponseSpec`、`ChatClient$StreamResponseSpec`、`ChatClient$ChatClientRequestSpec`、`ChatClient$PromptSystemSpec`、`ChatClient$PromptUserSpec`、`ChatClient$Builder`、`ChatClient$AdvisorSpec`。

**结论**：标准入口是 `ChatClient.builder(chatModel).build()` → `prompt().system().user().call()/stream()`。Day1/Day2 按此实现。

### 2.2 `org.springframework.ai.embedding.EmbeddingModel`（spring-ai-model-2.1.0.jar）
```
public interface EmbeddingModel extends Model<EmbeddingRequest, EmbeddingResponse> {
  EmbeddingResponse call(EmbeddingRequest);
  default float[] embed(String);
  abstract float[] embed(Document);
  default List<float[]> embed(List<String>);
  default int dimensions();
}
```
**结论**：Day4 用 `embed(String)` / `embed(Document)`，不再手写 HTTP embeddings。

### 2.3 `com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel`（spring-ai-alibaba-dashscope-2.1.0.1.jar）
```
public final class DashScopeChatModel implements ChatModel {
  public DashScopeChatModel(DashScopeApi, DashScopeChatOptions, ToolCallingManager,
                            RetryTemplate, ObservationRegistry);
  public DashScopeChatModel(DashScopeApi, DashScopeChatOptions, ToolCallingManager,
                            RetryTemplate, ObservationRegistry, ToolCallValidator);
  public ChatResponse call(Prompt);
  public Flux<ChatResponse> stream(Prompt);
  public void setDashScopeChatOptions(DashScopeChatOptions);
}
```
**关键发现**：`DashScopeChatModel` **无 `builder()`**——是构造器注入 `DashScopeApi`。
`com.alibaba.cloud.ai.dashscope.api.DashScopeApi` 有 `public static Builder builder()`。
**结论**：KB-AI-001 用 `DashScopeApi.builder()...build()` + `new DashScopeChatModel(api, options, ...)` 编程式构造。方案 v2 中"builder"表述以本条为准。

### 2.4 `com.alibaba.cloud.ai.graph.agent.ReactAgent`（agent-framework-2.1.0.1.jar）
```
public class ReactAgent extends BaseAgent {
  public static Builder builder();
  public AssistantMessage call(String) throws GraphRunnerException;
  public AssistantMessage call(String, RunnableConfig) throws GraphRunnerException;
  public <T> T callStructured(String, Class<T>) throws GraphRunnerException;
  public AssistantMessage call(List<Message>) throws GraphRunnerException;
}
```
**结论**：Day7/Day12 走 `ReactAgent.builder()`；受控循环参数在 Builder 上（KB-AI-004 再 javap Builder 细项）。

### 2.5 `com.alibaba.cloud.ai.graph.CompiledGraph`（graph-core-2.1.0.1.jar）
```
public class CompiledGraph {
  public List<String> inlineGraphPath(String);
  public List<StateSnapshot> getStateHistory(RunnableConfig);
  public Optional<InterruptionMetadata> getPendingInterruption(RunnableConfig);
  public StateSnapshot getState(RunnableConfig);
  public RunnableConfig updateState(RunnableConfig, Map<String,Object>, String);
  public RunnableConfig forkState(...);
}
```
**结论**：Day8 状态落盘/恢复走 `CompiledGraph.getState/updateState` + managed checkpoint（配置在 KB-AI-005 核验）。

### 2.6 `org.springframework.ai.chat.model.ChatResponse`
```
getResult() / getResults() / getMetadata() -> ChatResponseMetadata
```
**结论**：Day1 token 计量、Day9 Interceptor 从 `getMetadata().getUsage()` 取真实 token。

## 3. 对方案 v2 的修正
- `DashScopeChatModel` 无 builder：`DashScopeApi.builder()` + 构造器注入（已记录，KB-AI-001 采纳）。
- `spring-ai-alibaba-starter-dashscope` 未引入（避免缺 key 自动配置失败）；改用纯库 `spring-ai-alibaba-dashscope` + `spring-ai-starter-model-openai`，均满足"标准 API"。
- 本地 Maven 仓库为 `E:\repo`，非 `~/.m2`；所有构建命令需带 TLS 绕开参数。

## 4. 证据索引
- 命令：`javap -classpath "E:\repo\...\spring-ai-model-2.1.0.jar;..." <class>`
- 拉取：`mvn -f server/pom.xml -q dependency:go-offline` exit 0
- 编译：`mvn -f server/pom.xml -q -DskipTests compile` exit 0
