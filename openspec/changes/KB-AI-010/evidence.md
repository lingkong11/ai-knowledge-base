# KB-AI-010 G4 证据（一问一办端到端主流程）

## 1. 环境指纹

- OS：Windows（win32），shell：bash；JDK17（D:/Install/JDK17）。
- 后端栈：Spring Boot 4.2.0 + Spring AI Alibaba 2.1.0.1；Maven local repo `E:/repo`。
- 测试通道：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test`（Surefire 3.6.1）。
- 无模型 key、无 PG daemon；用假 `LlmPort` + 内存检索函数 + MockMvc（memory checkpoint + H2）验证编排。

## 2. 门禁结果

| 门禁 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 908d468891aef9987211c4403e7eef5e77d583cf | exit 0，44 测试类 / 139 测试全绿，fail 0 / error 0 / skipped 0 |
| dev-loop lint staged | `dev_loop_lint.py --root . --staged` | 各卡提交前 | exit 0，零 block（规格/T1/T2 各一次） |
| dev-loop lint dupes | `dev_loop_lint.py --root . --dupes` | 908d468891aef9987211c4403e7eef5e77d583cf | exit 0，零 block |
| domain 依赖 | `grep framework imports conversation/domain/` | 同上 | 零命中，domain JDK-only |
| 生产打包 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package` | 同上 | exit 0，jar 230M |
| 契约对齐 | Controller 端点 + Security 放行 + 逐字段映射 | 同上 | 2 端点 + `/api/conversation/**` 放行，字段对齐（见 §3） |

- 覆盖率：conversation 四个新增类（ContextBuilder/RagQueryUseCase/OneShotQueryUseCase/Controller）由 4 个测试类 / 10 项测试覆盖主路径与边界（编号拼接、空降级、逐字段映射、调用顺序、threadId 校验、端点 200/400、one-shot→pending 联动）；检索/模型/Agent 复用前序 change 测试，不重复计数。G4 tree：908d468891aef9987211c4403e7eef5e77d583cf。
- 每卡红灯→实现→绿灯：T1（ContextBuilderTest/RagQueryUseCaseTest 红灯编译失败 → 实现 → 定向 exit 0）、T2（OneShotQueryUseCaseTest/ConversationControllerTest 红灯缺类 → 实现 → 修 `topK` 基本类型 Jackson 反序列化 400 + `content()` 字段名 → 定向 exit 0）。

## 3. 契约对齐表（conversation ↔ 既有 DTO）

| 本 change 类型 | 事实源 | 字段/签名 |
|---|---|---|
| SourceRef | RetrievedChunk（KB-AI-003） | chunkId/docId/content/score/source 5 字段 ✓ |
| RagAnswer | LlmResponse.usage()（KB-AI-001） | answer/sources + prompt/completion/totalTokens ✓ |
| RagQueryUseCase 入参 | FilterSpec + PromptRenderer.render(q, ctx) + LlmPort.call | `BiFunction` 检索注入，context 进 user 段 ✓ |
| OneShotResult.agentAnswer/brakeReason | ReActCallResult(ok, content, reason)（KB-AI-004） | `content()` + `reason().name()`=PAUSED ✓（api-verify 已修正笔误） |
| OneShotQueryUseCase.call | AgentSessionUseCase.call(threadId, tool, args)（KB-AI-005/007） | leave_apply → PAUSED，threadId 透传 ✓ |
| `/api/conversation/query` | ConversationDtos.QueryRequest | tenantId/question/topK/kbIds/docTypes，topK 缺省 5 ✓ |
| `/api/conversation/one-shot` | ConversationDtos.OneShotRequest | tenantId/question/threadId/topK ✓ |
| 审批续跑 | `POST /api/agent/approve`（KB-AI-007） | 复用，pause 后批准续跑 ✓ |

## 4. 交付内容

- conversation context：`SourceRef` / `RagAnswer` / `ContextBuilder`（domain JDK-only）；`RagQueryUseCase` / `OneShotQueryUseCase` / `OneShotResult`（application）；`ConversationConfig`（infrastructure）；`ConversationController` / `ConversationDtos`（interfaces）。
- `POST /api/conversation/query`：检索命中拼 context → `PromptRenderer.render(q, ctx)` → `LlmPort.call` → 带逐字段来源的回答（空检索不编造来源）。
- `POST /api/conversation/one-shot`：先带来源回答制度问题，再以同一 threadId 调 `leave_apply`（触发 PAUSED），返回 threadId + 审批原因；复用 KB-AI-007 的 `GET /api/agent/pending/{threadId}` 与 `POST /api/agent/approve` 完成审批续跑。
- 规格：proposal/contract/design/tasks/api-verify（94bc817）；契约笔误修正（T2 提交 78fd0eb 内）。
- SecurityConfig 放行 `/api/conversation/**`。

## 5. 未覆盖（如实记录）

- 真实 DashScope 模型 / pgvector / ReactAgent 图执行未端到端跑（本机无 key、无 PG daemon）；用假 LlmPort + 内存检索函数 + MockMvc 验证编排契约与 pause→pending 联动。
- one-shot 的写工具与参数是装配期固定值（`leave_apply` / `{"days":2,"reason":"年假"}`），非请求参数；如需任意工具/参数的一问一办属范围外扩展。
- 不做 Day13–14 三演示脚本（curl / 极简 HTML，另卡）；前端 client/ 页面已在 KB-AI-009 落地，本 change 不重复。
- KB-AI-006（Token 计量/限流/降级）与 KB-AI-008（README/话术）未涉及；本 change 不改其范围。

## 6. 回滚

- 保留分支 `feat/KB-AI-010`；回滚合并：`git revert -m 1 056f0f6`。
- 本 change 纯新增（conversation context + 2 端点 + Security 放行一行），无数据迁移、无 schema 变更。
- 未 push、未打 tag、未发布；origin/dev 未更新。
