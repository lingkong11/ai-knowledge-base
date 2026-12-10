# KB-AI-009 前后端契约（逐字段对齐后端 DTO）

> 事实源：后端 `server/src/main/java/com/ai/kb/**/interfaces/*Dtos.java` 与 application/domain record。
> 前端 `api/types.ts` 必须逐字段镜像；下划线命名不做，保持 camelCase。

## 1. 健康检查

```
GET /api/health  ->  { status: "UP" }
```

## 2. 聊天（modelgateway）

```
POST /api/chat
  request : { question: string }              // ChatDtos.ChatRequest
  response: { answer: string; provider: string;
              usage: { promptTokens: number; completionTokens: number; totalTokens: number } }  // ChatReply
  error   : { error: string }                 // ErrorDto, HTTP 500

GET /api/chat/stream?question=<encoded>       // SSE, text/event-stream
  event "chunk": { text: string; done: boolean }   // ChunkDto(done=false)
  event "done" : { provider: string; totalTokens: number }  // DoneDto
  event "error": { error: string }                 // ErrorDto
```

- 注意：`ChatReply` 字段是 `answer`（不是 text）；`DoneDto` 是 `totalTokens`（不是 streamedChars）。

## 3. 检索（retrieval）

```
POST /api/search
  request : { tenantId: string; kbIds: string[]; docTypes: string[]; topK: number; queryVector: string }
  response: { hits: Array<{ chunkId: string; docId: string; content: string; score: number; source: string }> }
```

## 4. Agent（agent）

```
POST /api/agent/call
  request : { threadId: string; tool: string; argsJson: string }
  response: { ok: boolean; content: string; reason: BrakeReason }

GET  /api/agent/checkpoint/{threadId}
  -> 200 { threadId: string; checkpointId: string;
           state: { steps: Array<{ seq: number; node: string; toolName: string;
                                    argsHash: string; result: string; reason: string }>;
                    usedTokens: number; seenCalls: Record<string, number>;
                    nextNode: string; pendingApproval: PendingApproval | null } }
  -> 404 无 checkpoint

GET  /api/agent/pending/{threadId}
  -> 200 { threadId: string; toolName: string; argsJson: string }  // PendingApproval
  -> 404 无待审批

POST /api/agent/approve
  request : { threadId: string; action: "approve" | "reject" }
  response: { ok: boolean; content: string; reason: BrakeReason }
  error   : 400 非法 action / 无 action；404 无 pending

BrakeReason 枚举（字符串）: NONE | MAX_STEPS | TOKEN_BUDGET | DUPLICATE_CALL | PAUSED | REJECTED
```

## 5. 评估（evaluation）

```
GET /api/eval/report
  -> { datasetVersion: string; sampleCount: number; hitRate: number;
       failures: Array<{ question: string; category: FailureCategory; detail: string }>; note: string }

GET /api/eval/rerank-report
  -> { datasetVersion: string; sampleCount: number; beforeHitRate: number;
       afterHitRate: number; improvedCases: number; regressedCases: number }

FailureCategory 枚举（字符串）: NO_RECALL | FILTERED | RANKED_OUT
```

## 6. 前端内部纯逻辑契约（可测）

- `parseSseChunk(buffer: string): { events: ParsedEvent[]; rest: string }`：按 `\n\n` 分割完整帧，保留未完整帧到 rest；每帧取 `event:`（默认 message）与 `data:`（可多行合并）；忽略注释行。
- `approvalTransition(state, action): ApprovalState`：PAUSED 状态下 approve→APPROVED、reject→REJECTED；非 PAUSED 不变；未知 action 抛错。
- `buildStreamUrl(base, question): string`：`question` 经 encodeURIComponent 编码，保留 base 现有 query。

## 7. 契约对齐验证

- vue-tsc 类型检查覆盖所有 DTO 镜像字段。
- G4 逐字段核对 `api/types.ts` 与后端 record（见 evidence 契约对齐表）。
