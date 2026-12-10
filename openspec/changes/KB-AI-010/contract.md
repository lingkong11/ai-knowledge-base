# KB-AI-010 契约

## 1. domain（JDK-only，禁止框架 import）

```java
public record SourceRef(String chunkId, String docId, String content, double score, String source) {}
public record RagAnswer(String answer, List<SourceRef> sources,
                        int promptTokens, int completionTokens, int totalTokens) {}
public final class ContextBuilder {
    public String build(List<SourceRef> refs); // 空列表 -> ""
}
```

- `SourceRef` 五字段与 `RetrievedChunk` 同名同类型，逐字段映射，不丢 score/source。
- `RagAnswer.sources` 不可为 null；空检索时为空列表（不是 null）。
- `ContextBuilder.build` 对每条来源生成形如 `[1] (chunkId=..., docId=...) content` 的编号块，多条以换行分隔；`null` 或空列表返回空串。

## 2. application

```java
public class RagQueryUseCase {
    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort);
    public RagAnswer answer(FilterSpec spec, String question);
}

public record OneShotResult(RagAnswer answer, String threadId, String toolName,
                            String agentAnswer, String brakeReason) {}

public class OneShotQueryUseCase {
    public OneShotQueryUseCase(RagQueryUseCase rag, AgentSessionUseCase sessions,
                               String writeTool, String writeArgsJson);
    public OneShotResult run(FilterSpec spec, String question, String threadId);
}
```

- `RagQueryUseCase.answer`：① `search.apply(spec, question)`；② 逐字段映射 `SourceRef`；③ `renderer.render(question, contextBuilder.build(refs))`；④ `llmPort.call(request)`；⑤ 组 `RagAnswer`。usage 从 `LlmResponse.usage()` 取，total 用 `TokenUsage.totalTokens()`。
- `OneShotQueryUseCase.run`：① `rag.answer(spec, question)`；② `sessions.call(threadId, writeTool, writeArgsJson)`；③ 组 `OneShotResult`。`threadId` 空抛 `IllegalArgumentException`；`agentAnswer` 取 `ReActCallResult.content()`，`brakeReason` 取 `.reason().name()`（写工具为 `PAUSED`）。
- 顺序保证：先 answer 后 call（测试用调用序列断言）。

## 3. interfaces（REST）

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/conversation/query` | `{tenantId, question, topK?, kbIds?, docTypes?}` | `RagAnswer` JSON |
| POST | `/api/conversation/one-shot` | `{tenantId, question, threadId, topK?}` | `OneShotResult` JSON |

- `question` / `tenantId` / `threadId` 均 `@NotBlank`；`topK` 缺省 5、需 > 0。
- 非法参数返回 400（`@Valid` + `IllegalArgumentException` handler）。
- 控制器只做 DTO ↔ domain 映射与校验，业务在 application。

## 4. 复用契约（不改）

- `POST /api/agent/approve`：`{threadId, action: approve|reject}` — KB-AI-007 既有，用于 one-shot 触发 pause 后续跑。
- `GET /api/agent/pending/{threadId}` — KB-AI-007 既有，用于验证 pause 已落盘。
- `HybridRetrievalUseCase.search(FilterSpec, String question)` — KB-AI-003 既有签名。
- `PromptRenderer.render(String question, String context)` — KB-AI-001 既有重载。
