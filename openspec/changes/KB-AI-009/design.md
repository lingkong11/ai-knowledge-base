# KB-AI-009 方案设计

## 选型

- Vue 3 + Vite + TypeScript + Pinia + vue-router（沿用 client/ 既有栈，package.json 已具备）。
- 测试：Node 22 内置 `node:test` + `--experimental-strip-types`（已实测可直接跑 .ts，零新增依赖）；纯逻辑抽为无 DOM 依赖的 `.ts` 模块，Vue 组件不进单测，靠 vue-tsc + build 验收。
- CSS：沿用原型的 CSS 变量主题方案（3 套 `[data-theme]`），搬入全局样式，组件用语义类名。

## 模块边界

```
client/src/
├── main.ts                 挂载 + Pinia + router
├── App.vue                 布局壳（侧栏 + 顶栏 + router-view + 主题）
├── api/
│   ├── client.ts           fetch 封装 + URL 构造（纯逻辑，可测）
│   └── types.ts            后端 DTO 的 TS 镜像（逐字段对齐 contract）
├── domain/
│   ├── sse.ts              SSE 事件流解析器（纯逻辑，可测）
│   └── approval.ts         Agent 审批状态机（纯逻辑，可测）
├── stores/
│   ├── theme.ts            主题状态（localStorage 持久化）
│   └── session.ts          问答会话 + Agent threadId
├── router.ts               6 路由
├── styles/theme.css        3 主题变量 + 通用组件样式
└── views/
    ├── DashboardView.vue   工作台
    ├── KnowledgeView.vue   知识库
    ├── DocumentsView.vue   文档管理
    ├── ChatView.vue        智能问答（POST chat + SSE + stop）
    ├── ModelView.vue       模型与配置
    ├── AdminView.vue       管理后台（eval + rerank + agent 面板）
    └── AgentPanel.vue      Agent 任务面板（call/pending/approve/checkpoint）
```

## 契约策略

- `api/types.ts` 严格镜像后端 DTO（见 contract.md）；字段不一致时以后端为准。
- SSE 事件名固定 `chunk` / `done` / `error`；解析器按 `event:` + `data:` 行处理，容错未知事件。
- 无 key 降级：后端 Mock 返回，前端不伪造数据；健康接口不可达时页面显示降级提示。

## 状态与错误

- 主题：Pinia store + localStorage，刷新保持；默认 lumen（B）。
- 问答：本地消息数组；发送后置 loading，SSE chunk 追加到当前答案气泡，done 回填 usage，error 显示错误气泡；stop 关闭 EventSource。
- Agent：threadId 由前端生成（UUID），call 返回 PAUSED 时拉 pending 显示审批条；approve/reject 后用新结果更新；checkpoint 端点用于展示步数/token/nextNode。

## 测试策略

- 红灯→实现→绿灯：`sse.test.ts`（事件分段/未知事件/换行）、`approval.test.ts`（PAUSED→approve/reject）、`client.test.ts`（URL query 编码/路径构造）。
- UI 门禁：vue-tsc --noEmit exit 0、npm run build exit 0、原型结构对照（导航 6 项/主题 3 个/端点接线）。
- 覆盖率：纯逻辑模块行覆盖软检查，不强制数值（Build-UI 裁剪）。

## 风险与回滚

- 风险：无头环境无法真实浏览器截图；后端未起时 UI 交互靠 Mock 降级显示。
- 回滚：保留 feat/KB-AI-009 分支；`git revert -m 1 <merge>`；不动后端。
