# KB-AI-010 API 签名核验

本 change 不引入新的第三方 API；复用签名已在前序 change 用 javap / 源码核对，此处记录来源与复用点。

## 复用签名（已核验，非本 change 新引入）

| 签名 | 来源 | 核验方式 |
|---|---|---|
| `HybridRetrievalUseCase.search(FilterSpec, String) : List<RetrievedChunk>` | KB-AI-003 | 源码 `server/.../retrieval/application/HybridRetrievalUseCase.java` |
| `FilterSpec(String tenantId, List<String> kbIds, List<String> docTypes, int topK)` | KB-AI-002 | 源码 + 构造器校验 |
| `RetrievedChunk(String chunkId, String docId, String content, double score, String source)` | KB-AI-003 | 源码 record |
| `PromptRenderer.render(String question, String context) : LlmRequest` | KB-AI-001 | 源码（context 段进入 user 段，与问题隔离） |
| `LlmPort.call(LlmRequest) : LlmResponse` | KB-AI-001 | 源码接口 |
| `LlmResponse(String text, String provider, TokenUsage usage)` | KB-AI-001 | 源码 record |
| `TokenUsage(int promptTokens, int completionTokens, int totalTokens)` | KB-AI-001 | 源码 record |
| `AgentSessionUseCase.call(String threadId, String toolName, String argsJson) : ReActCallResult` | KB-AI-005/007 | 源码 |
| `ReActCallResult(boolean ok, String content, BrakeReason reason)` | KB-AI-004 | 源码 record（`reason().name()` → `PAUSED`，content 取第二个参数） |
| `POST /api/agent/approve` / `GET /api/agent/pending/{threadId}` | KB-AI-007 | `AgentController.java` + ControllerTest |

## 本 change 新增签名（编译期由 vue-tsc 无关，Java 由 javac 校验）

- `ContextBuilder.build(List<SourceRef>) : String`
- `RagQueryUseCase.answer(FilterSpec, String) : RagAnswer`
- `OneShotQueryUseCase.run(FilterSpec, String, String) : OneShotResult`

上述新增签名由 T1/T2 红灯测试的编译失败证据 + 绿灯通过证据双重确认，无需额外 javap。

## 未覆盖

- 真实 DashScope 模型 / pgvector / ReactAgent 图执行未端到端跑（本机无 key、无 PG daemon）；本 change 用假 LlmPort + 内存检索函数 + MockMvc 验证编排与契约。
