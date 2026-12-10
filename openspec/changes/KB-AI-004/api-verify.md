# API 签名核验（javap 实证）

核验目的：D1/D2/D4 决策依赖的框架能力，开工前确认真实存在，避免凭记忆写代码。工具 `D:/Install/JDK17/bin/javap.exe`。

## 1. Rerank（D4=T0）

jar：`E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-dashscope/2.1.0.1/spring-ai-alibaba-dashscope-2.1.0.1.jar`

```text
com.alibaba.cloud.ai.model.RerankModel        : call(RerankRequest) -> RerankResponse
com.alibaba.cloud.ai.model.RerankRequest      : (String query, List<Document> instructions, RerankOptions)
com.alibaba.cloud.ai.model.RerankResponse     : getResults() -> List<DocumentWithScore>
com.alibaba.cloud.ai.dashscope.rerank.DashScopeRerankModel.builder()
  -> dashScopeApi(DashScopeApi) / defaultOptions(DashScopeRerankOptions) / build()
DashScopeRerankOptions.Builder (AbstractBuilder 泛型自返回):
  model(String) / topN(Integer) / instruct(String) / returnDocuments(Boolean) / build()
```

结论：模型名 `qwen3.7-text-rerank` 可作为 `model()` 参数；`topN()` 直接映射。本 change 用 Mock 适配器，真实 DashScope 调用未启用（无 key + Golden Set 无正文），如实记录。

## 2. ReactAgent 三重刹车（D1=①）

jar：`E:/repo/com/alibaba/cloud/ai/spring-ai-alibaba-agent-framework/2.1.0.1/spring-ai-alibaba-agent-framework-2.1.0.1.jar`

```text
ReactAgent.builder() -> com.alibaba.cloud.ai.graph.agent.Builder
Builder.toolCallLimits(int maxCallsPerTool, int maxTotalToolCalls)   ← 轮次/单工具上限
Builder.toolExecutionTimeout(Duration)
Builder.toolPermissionPolicy(ToolPermissionPolicy)                   ← HITL（Day12）
Builder.hooks(Hook...) / interceptors(Interceptor...)
Builder.contextWindowPolicy(ContextWindowPolicy)                     ← token 预算钩子
Builder.saver(BaseCheckpointSaver)                                   ← D2 checkpoint
Builder.methodTools(Object...)                                       ← T1 工具注册
ReactAgent.getStateGraph() / getCompiledGraph()                      ← 原理图可查
ReactAgent.interrupt(...) / getThreadState(String threadId)          ← 暂停与续跑
```

关键修正：`maxTotalToolCalls` **没有独立 setter**，必须通过 `toolCallLimits(maxPerTool, maxTotal)` 设置。本 change 的 `ReactAgentBrakeConfig` 据此把 `AgentBudget` 映射到框架参数；`argsHash` 去重由领域 `TripleBrake` 承担（框架无现成字段）。

## 3. Tool 注册与校验（T1）

- `spring-boot-starter-validation` 已在 `server/pom.xml`，`jakarta.validation.Validator` 可用（Hibernate Validator 9.1.6.Final 实测）。
- `Builder.methodTools(Object...)` 可注册带 `@Tool` 的方法；本 change 未实例化真实 ReactAgent（无模型 key），工具闭环由 `ToolCallUseCase` + `ToolRegistry` 独立测试证明。
