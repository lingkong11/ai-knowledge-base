# KB-AI-010 设计

## 选型与边界

新增 `com.ai.kb.conversation` context，只做编排，不重复实现检索 / 模型 / Agent 能力：

| 层 | 类型 | 职责 |
|---|---|---|
| domain | `SourceRef` | 来源卡片值对象，映射 `RetrievedChunk`，JDK-only |
| domain | `RagAnswer` | answer + sources + usage，JDK-only（usage 用基本 int 三元组，不引入 modelgateway 类型） |
| domain | `ContextBuilder` | 把 `List<SourceRef>` 拼成带编号的 context 字符串；空列表降级为空串 |
| application | `RagQueryUseCase` | 检索 → 来源映射 → context → `PromptRenderer.render(question, context)` → `LlmPort.call` → `RagAnswer` |
| application | `OneShotQueryUseCase` | 先 `RagQueryUseCase`，再 `AgentSessionUseCase.call`；组装 `OneShotResult` |
| application | `OneShotResult` | answer + sources + threadId + agentOutcome + brakeReason |
| infrastructure | `ConversationConfig` | Spring 装配，注入既有 bean |
| interfaces | `ConversationController` / `ConversationDtos` | 两个 POST 端点 + 校验 |

**为什么注入 `LlmPort` + `PromptRenderer` 而非 `ChatUseCase`**：`ChatUseCase.chat(question)` 无 context 入参，`stream` 同理；带来源回答必须有 context 段，因此直接用 `PromptRenderer.render(question, context)` + `LlmPort.call`，不改 KB-AI-001 冻结契约。

**为什么 `RagQueryUseCase` 接 `BiFunction<FilterSpec, String, List<RetrievedChunk>>` 而不是 `HybridRetrievalUseCase`**：与 `RetrievalUseCase` 一致的端口注入风格，测试可用内存函数替代真实 JDBC，domain/application 不依赖 infrastructure。生产装配传 `hybridRetrievalUseCase::search`。

## 状态与错误

- `FilterSpec` 由请求携带的 tenantId / topK 构造，kbIds/docTypes 为空表示不收窄（沿用 KB-AI-002 校验）。
- 空检索不视为错误：`ContextBuilder` 降级为空串，`RagAnswer.sources` 为空列表，由模型按「依据不足说不确定」的 prompt 约束作答。
- `threadId` 为空时 `OneShotQueryUseCase` 抛 `IllegalArgumentException`，Controller 映射 400（与 `AgentSessionUseCase` 既有校验一致）。
- 写工具 pause 不是失败：`OneShotResult.brakeReason=PAUSED`，前端凭此走审批续跑，复用 `POST /api/agent/approve`。

## 测试策略

- domain `ContextBuilderTest` / `SourceRefTest`：编号拼接、空降级、字段映射——纯 JUnit。
- application `RagQueryUseCaseTest` / `OneShotQueryUseCaseTest`：注入内存检索函数 + 假 `LlmPort`，断言 context 注入、来源映射、编排顺序与 pause 结果。
- interfaces `ConversationControllerTest`：SpringBootTest + MockMvc（memory provider + H2），断言端点 200/400、字段结构、one-shot 的 threadId 可被 `GET /api/agent/pending` 读到。
- 覆盖率：conversation 各层行覆盖 ≥90%；检索 / 模型 / Agent 复用既有测试，不重复计数。

## 风险与回滚

- 风险：`LlmPort` 真实实现无 key 时不可用——本 change 用假端口测试，真实调用列为未覆盖，不改变既有 provider 行为。
- 风险：`POST /api/conversation/one-shot` 一次请求含模型调用 + checkpoint 写入，属同步长链路——本次仅验证契约与编排顺序，不引入异步 / SSE（SSE 已在 KB-AI-009 Chat 页）。
- 回滚：保留 `feat/KB-AI-010` 分支；`git revert -m 1 <merge>`；配置与端点均为新增，无数据迁移。
