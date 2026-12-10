# KB-AI-009 卡表

> 每卡固定流程：沿用 develop-loop 标准内环（规则见 skill `references/task-types.md` 与 `SKILL.md` §4），本 change 不复制流程散文（避免 DL011 重复）。
> commit 前缀：`feat(KB-AI-009): T<n> …`；一卡一 commit；只提交本卡文件。

## T1 应用骨架与静态视图（in_review 待定）

- 目标：路由 + Pinia + 布局壳 + 工作台/知识库/文档管理三视图；3 主题切换；API 类型镜像与 fetch 封装。
- 文件：`src/main.ts`、`src/App.vue`、`src/router.ts`、`src/api/{client,types}.ts`、`src/stores/theme.ts`、`src/styles/theme.css`、`src/views/{Dashboard,Knowledge,Documents}View.vue`、`src/domain/sse.ts`、`src/**/*.test.ts`（本卡部分）。
- 验证：红灯 `client.test.ts`/`sse.test.ts` → 实现 → 绿灯；`npx vue-tsc --noEmit`、`npm run build`。
- DoD：测试 exit 0、类型检查 0 错误、构建成功、lint 零 block、commit。

## T2 智能问答 SSE 真实接线（依赖 T1）

- 目标：问答页接 `POST /api/chat` 与 `GET /api/chat/stream`，来源/用量/停止生成；会话 store。
- 文件：`src/views/ChatView.vue`、`src/stores/session.ts`、`src/domain/sse.ts`（如需扩展）、`src/domain/sse.test.ts`。
- 验证：`sse.test.ts` 分段/未知事件/换行 → 绿灯；vue-tsc + build。
- DoD：同上；SSE 事件名与后端 DTO 对齐（chunk/done/error）。

## T3 Agent 任务面板与评估（依赖 T1）

- 目标：Agent 面板 call/pending/approve/checkpoint 闭环；审批状态机；管理后台接 eval 与 rerank 报告。
- 文件：`src/views/AgentPanel.vue`、`src/views/AdminView.vue`、`src/domain/approval.ts`、`src/domain/approval.test.ts`、`src/api/client.ts`（如需扩展）。
- 验证：`approval.test.ts` 状态流转 → 绿灯；vue-tsc + build。
- DoD：同上；审批 reason 与 BrakeReason 对齐。

## G4 收口（change 级）

- 全量：`npm test`（全部 .test.ts）、vue-tsc、build、lint staged/dupes、契约逐字段对齐、evidence。
- 本地 `--no-ff` 合并回 dev；不 push。
