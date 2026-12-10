# KB-AI-009 G4 证据（前端全量）

## 1. 环境指纹

- OS：Windows（win32），shell：bash；Node v22.23.4 / npm 10.9.9。
- 前端栈：Vue 3.5 + Vite 6.4.6 + TS 5.7 + Pinia 2.3 + vue-router 4.5 + Element Plus 2.9（沿用 client/ 既有依赖，未新增包）。
- 测试通道：`node --experimental-strip-types --test tests/*.test.ts`（Node 内置，零新增依赖；javap 实证见 api-verify.md）。
- 后端：未改动；契约基于 KB-AI-000~007 已落地的 DTO 源码（2026-12-10 读取）。

## 2. 门禁结果

| 门禁 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量单测 | `node --experimental-strip-types --test tests/*.test.ts` | daccdd6dcbea63a560d6aa6fd8a7f4fa9472a994 | exit 0，4 测试类 / 22 测试全绿，fail 0 |
| 类型检查 | `npx vue-tsc --noEmit` | 同上 | exit 0，零错误 |
| 生产构建 | `npm run build` | 同上 | exit 0，dist JS 133.72kB / gzip 51.49kB，CSS 14.69kB |
| dev-loop lint staged | `dev_loop_lint.py --root . --staged` | 各卡提交前 | exit 0，零 block（T1/T2/T3/规格修正各一次） |
| dev-loop lint dupes | `dev_loop_lint.py --root . --dupes` | daccdd6dcbea63a560d6aa6fd8a7f4fa9472a994 | exit 0，零 block |
| 契约对齐 | types.ts 逐字段 vs 后端 record | daccdd6dcbea63a560d6aa6fd8a7f4fa9472a994 | 18 类型全部对齐（见 §3） |

- 覆盖率：纯逻辑模块（sse/client/answer-accumulator/approval）由 22 项单测覆盖主路径与边界（残帧、多帧、CRLF、未知事件、审批幂等、reset/stop）；Vue 组件行覆盖率未强制数值（Build-UI 门禁裁剪，见 §5 未覆盖）。G4 tree：daccdd6dcbea63a560d6aa6fd8a7f4fa9472a994。
- 每卡红灯→实现→绿灯：T1（client/sse 测试红灯 ERR_MODULE_NOT_FOUND → 实现 → 11/11 绿）、T2（answer-accumulator 红灯 → 实现 → 绿，累计 17）、T3（approval 红灯 → enum strip-types 受限改 const 对象 → 5/5 绿，累计 22）。

## 3. 契约对齐表（前端 types.ts ↔ 后端 DTO）

| 前端类型 | 后端事实源 | 字段 |
|---|---|---|
| ChatReply | ChatDtos.ChatReply | answer/provider/usage ✓（非 text） |
| UsageDto | ChatDtos.UsageDto | promptTokens/completionTokens/totalTokens ✓ |
| ChunkDto/DoneDto/ErrorDto | ChatDtos 同名 record | text/done；provider/totalTokens；error ✓ |
| SearchRequest/HitDto/SearchResponse | SearchDtos 同名 record | 5/5/1 字段 ✓（封装未接 UI，见 §5） |
| ReActCallResult | record(ok,content,reason) | 3 字段 ✓ |
| BrakeReason | enum 6 值 | NONE/MAX_STEPS/TOKEN_BUDGET/DUPLICATE_CALL/PAUSED/REJECTED ✓ |
| AgentStepRecord | record 6 字段 | seq/node/toolName/argsHash/result/reason ✓ |
| PendingApproval | record 3 字段 | threadId/toolName/argsJson ✓ |
| AgentRunState | record 5 字段 | steps/usedTokens/seenCalls/nextNode/pendingApproval ✓ |
| AgentCheckpoint | record 3 字段 | threadId/checkpointId/state ✓ |
| AgentCallRequest / AgentApproveRequest | record 3/2 字段 | ✓ |
| EvalReport / FailureCase / FailureCategory | record 5 字段 / 3 字段 / enum 3 值 | ✓ |
| RerankComparison | record 6 字段 | ✓ |

- SSE 事件名 chunk/done/error 与 ChatController.sink() 一致；后端 nginx.conf 已 proxy_buffering off。

## 4. 交付内容

- 6 视图：工作台/知识库/文档管理/智能问答/模型与配置/管理后台（原型结构、卡片/表格/标签/流水线图对齐）。
- 3 主题：A 曜石玻璃 / B 智识浅岩（默认）/ C 靛蓝秩序，Pinia + localStorage 持久化。
- 问答页：POST /api/chat 非流式 + GET /api/chat/stream SSE 逐块、停止生成、token 用量；答案累积器单测。
- Agent 面板：call → pending → approve/reject → checkpoint 闭环；审批状态机单测；BrakeReason 中文标签。
- 管理后台：eval/report 与 rerank-report 真实数值、失败归因分类、Rerank 前后对比。
- 规格：proposal/contract/design/tasks/api-verify（c159711）；范围澄清（510acdb）。

## 5. 未覆盖（如实记录）

- 无头环境未做真实浏览器截图/交互录制（Build-UI 通常要求原型/截图验收）；以 vue-tsc + build + 原型结构对照 + 纯逻辑单测替代。
- 后端未启动时 UI 靠降级提示（health 不可达显示"后端未连接"）；未做前后端联调实跑（无本地 PG/DashScope key）。
- 问答页来源卡片为演示结构：`POST /api/chat` 契约不含来源字段，`POST /api/search` 需 queryVector（前端无 embedding 能力），故不伪装为真实检索结果；真实来源展示需后端扩展 chat 响应（范围外，已在 proposal §非目标记录）。
- 文档上传/知识库增删改：后端无对应端点，保留原型交互提示。
- `POST /api/search` 已在 api/client.ts 封装但无 UI 消费。

## 6. 回滚

- 保留分支 `feat/KB-AI-009`；回滚合并：`git revert -m 1 3e6c374`。
- 本 change 纯前端，不动后端；dist 为构建产物未入库（gitignore）。
- 未 push、未打 tag、未发布；origin/dev 未更新。
