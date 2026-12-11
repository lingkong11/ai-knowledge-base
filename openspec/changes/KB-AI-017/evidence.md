# KB-AI-017 — G4 验证记录

- 实现提交：`5d7805b`（T2 流式RAG用例+SSE端点）、`508b00a`（T3 前端接线）、`9baab92`（补测）
- 规格冻结：`c4f319e`（分支 `feat/KB-AI-017`，从 dev@b5d893f）
- G4 tree：`1078e2008c4ee8f6d302f8525af4660fd1c631be`
- 日期：2026-12-11
- 状态：G4 通过，待用户确认合并

## 1. 需求与现状

用户要在智能问答页"选择查询的知识库范围"。定位：后端 `/api/conversation/query` 早已支持 `kbIds`
范围过滤与真实来源，但前端 `ChatView.vue:146-153` 的范围下拉是硬编码假选项（无 v-model），
问答走裸聊 `/api/chat*`（不带 kbIds/来源），来源区是 `demoSources` 假数据。本次补上断链。

## 2. 三项决策（用户确认）

- 多选知识库（复选列表 + "全部"快捷项）。
- 流式 RAG（后端新增带 kbIds 的 SSE 端点）。
- 空 kbIds = 检索本租户全部知识库。
- 来源传递：用户选"复用非流式 query 拿来源"——SSE done 契约不变，前端流结束后另调
  `/api/conversation/query` 拉 sources；代价两次检索+模型调用，如实记录。

## 3. 红灯 → 绿灯

| 阶段 | 命令 | 结果 |
|---|---|---|
| T1 红灯 | `mvn -Dtest=RagQueryUseCaseTest test` | EXIT=1；`stream(FilterSpec,String,LlmStreamSink)` 不存在 |
| T2 绿灯 | 定向 + 影响面（Rag/Conversation/Chat/OneShot） | EXIT=0；20 例全绿 |
| T3 红灯 | `node --test tests/rag-api.test.ts` | EXIT=1；`buildRagStreamUrl`/`ragQueryBody` 不存在 |
| T3 绿灯 | 前端全部测试 | EXIT=0；32 例全绿 |
| 覆盖率补测 | SSE chunk/error 通道 + answer/stream 异常分支 | 89.7% → **90.8%** |

## 4. 实现要点

- **后端**：`RagQueryUseCase.stream()` 复用 `retrieveSources`/`renderPrompt`（与 `answer()` 共用，避免漂移），
  改走 `LlmPort.stream()`；`ConversationController` 加 `GET /api/conversation/stream?question=&kbIds=&topK=`，
  tenantId 在线程内取 principal 封入 spec、异步线程不读 SecurityContext；`parseKbIds` 逗号拆分去重保序；
  SSE 事件 chunk/done/error 复用 `ChatDtos`，done 契约不变。
- **前端**：知识库多选来自真实 `listKnowledgeBases()`；流走 `buildRagStreamUrl`（带 kbIds/topK），
  流后 `ragQuery` 拉真实来源替换 demoSources；`SourceRefDto`/`RagAnswerDto` 逐字段镜像后端。
- **安全**：tenantId 只取 principal；kbIds 只在租户内收窄（`WHERE tenant_id=? AND kb_id IN(...)`）。

## 5. 真实 HTTP 冒烟（独立 8082 实例 + 真实 PG）

注册新用户（t-1cd98d…）→ 建两库（A 差旅库 / B 请假库）→ 各上传 1 篇差异化文档（均 COMPLETED, chunkCount=1）：

| 场景 | 请求 | 结果 |
|---|---|---|
| 范围=A 问"年假多少天" | `POST /api/conversation/query` kbIds=[A] | sources 仅差旅文档，**无 B 库年假内容** ✅ |
| 范围=A+B 问"年假多少天" | 同上 kbIds=[A,B] | sources 含年假+差旅两库文档 ✅ |
| 流式带范围 | `GET /api/conversation/stream?kbIds=A` | HTTP 200；event:chunk ×8 + event:done(provider=mock,totalTokens=30) ✅ |
| 无 token | `GET /api/conversation/stream` | HTTP 401 ✅ |
| 跨租户 | admin(t1) token 查新租户 KB-B | HTTP 200，sources=[]（不泄露）✅ |

注：8082 实例 LLM provider 为 mock（无 deepseek key 传入），答案文本为 mock 输出，但**检索范围过滤是真实
pgvector 召回**，这正是本 change 核心。来源字段真实。

## 6. 门禁

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 后端全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 9baab92 | EXIT=0；273 tests / 0 failures / 0 errors / 0 skipped |
| 覆盖率 | 同上（JaCoCo） | 9baab92 | 行覆盖率 1866/2054 = **90.8%**（达标） |
| 前端 | `npm test` + `vue-tsc --noEmit` + `vite build` | 508b00a | EXIT=0；32 tests；build 137.78 kB |
| 静态门禁 | `dev_loop_lint.py --staged` / `--dupes` | 9baab92 | lint: clean, EXIT=0 |

## 7. 未覆盖 / 已知现象

- 真实 deepseek/dashscope 模型调用未做（8082 实例无 key，provider=mock）；范围过滤与 SSE 链路已用真实 PG
  验证。生产环境配好 key 后逐字答案会更贴合问题，但来源由检索决定，不受影响。
- "复用 query 拿来源"是两次检索+模型调用（用户明确选择），同源同参、检索确定性保证来源真实；
  极端情况下流式文本与 query 答案措辞可能略有差异。
- 前端 `tenantId` 传占位 `principal`（后端只做 @NotBlank 校验后以 principal 覆盖），无安全影响。
- 8080 用户 IDEA 实例未动；新能力需重启应用生效。
- 未 push、未打 tag、未部署；合并需用户确认。
