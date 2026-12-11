# KB-AI-017 — 卡表

## T1 — 红灯：RagQueryUseCase.stream 流式用例

- [ ] `RagQueryUseCaseTest` 加 `streamsChunksWithRetrievedContext`：FakeLlm 实现 `LlmPort.stream`，
      逐块写 sink，断言 chunk 顺序、prompt 含检索原文与问题、空命中仍流式。
- [ ] 捕获红灯 EXIT=1（`stream` 方法不存在）。

## T2 — 实现流式 RAG 用例 + SSE 端点

- [ ] `RagQueryUseCase` 加 `stream(FilterSpec,String,LlmStreamSink)`，抽私有 renderPrompt 与 answer 共用。
- [ ] `ConversationController` 加 `GET /stream`（question/kbIds/topK），tenantId 取 principal，
      SSE 事件 chunk/done/error 复用 ChatController 模式。
- [ ] `ConversationControllerTest` 加 SSE 用例（kbIds 传入、跨租户隔离、参数校验）。
- [ ] 定向 + 影响面测试转绿，lint staged 零 block，commit。

## T3 — 红灯 + 实现前端契约与多选 UI

- [ ] `types.ts` 加 `SourceRefDto`/`RagAnswerDto`；`client.ts` 加 `ragQuery`；`kb.ts` 加 `buildRagStreamUrl`。
- [ ] node 测试先行红灯（URL 参数、请求体），实现后转绿。
- [ ] `ChatView.vue`：知识库多选（真实列表 + "全部"）、流走 RAG 端点、流后拉真实来源替换 demoSources。
- [ ] 前端测试 + vue-tsc + vite build 全绿，lint staged 零 block，commit。

## T4 — G4 收口

- [ ] 后端全量测试 + JaCoCo ≥90%；前端三门禁；lint --dupes。
- [ ] 真实 HTTP 冒烟（独立实例 + 真实 PG）：带 kbIds 的流式问答 + query 来源。
- [ ] evidence.md 汇总；合并需用户确认。
