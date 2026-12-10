# KB-AI-009 API 签名核验（javap / 源码实证）

> 本 change 不改后端，API 核验即"逐字段核对后端 DTO 源码"，事实源如下（2026-12-10 读取）。

| 前端类型 / 端点 | 后端事实源 | 核验结论 |
|---|---|---|
| `ChatReply.answer` | `ChatController.java` → `new ChatDtos.ChatReply(response.text(), provider, usage)`；record 字段 `answer/provider/usage` | 前端用 `answer`，非 `text` |
| `UsageDto` 三字段 | `ChatDtos.UsageDto(int,int,int)` | promptTokens/completionTokens/totalTokens |
| SSE 事件名 | `ChatController.sink()` → `.name("chunk"/"done"/"error")` | chunk/done/error 三种 |
| `DoneDto.totalTokens` | `ChatDtos.DoneDto(String provider, int totalTokens)` | 前端 done 事件读 totalTokens |
| `ErrorDto.error` | `ChatDtos.ErrorDto(String error)` | 前端 error 事件读 error |
| `SearchRequest` | `SearchDtos.SearchRequest(tenantId,kbIds,docTypes,topK,queryVector)` | 五字段对齐 |
| `HitDto` | `SearchDtos.HitDto(chunkId,docId,content,score,source)` | 五字段对齐 |
| `AgentCallRequest` | `AgentCallRequest(threadId,tool,argsJson)` | 三字段对齐 |
| `ReActCallResult` | `record(boolean ok, String content, BrakeReason reason)` | ok/content/reason |
| `AgentCheckpoint` | `record(threadId, checkpointId, AgentRunState state)` | 三层结构对齐 |
| `AgentRunState` | `record(steps,usedTokens,seenCalls,nextNode,pendingApproval)` | 五字段 + pending 可空 |
| `AgentStepRecord` | `record(seq,node,toolName,argsHash,result,reason)` | 六字段对齐 |
| `PendingApproval` | `record(threadId,toolName,argsJson)` | 三字段对齐 |
| `AgentApproveRequest` | `record(threadId, action)`，action ∈ approve/reject | 两字段对齐 |
| `BrakeReason` | 枚举 NONE/MAX_STEPS/TOKEN_BUDGET/DUPLICATE_CALL/PAUSED/REJECTED | 六个字符串值 |
| `EvalReport` | `record(datasetVersion,sampleCount,hitRate,failures,note)` | 五字段对齐 |
| `FailureCase` | `record(question,category,detail)` | 三字段对齐 |
| `RerankComparison` | `record(datasetVersion,sampleCount,beforeHitRate,afterHitRate,improvedCases,regressedCases)` | 六字段对齐 |
| SSE 无缓冲 | `client/nginx.conf` 已 `proxy_buffering off` | 部署链路支持流式 |

> 前端环境实证：Node v22.23.4，`node --experimental-strip-types` 可直接执行 TS，`node:test` 可用；vue-tsc / vite build 基线 exit 0。
