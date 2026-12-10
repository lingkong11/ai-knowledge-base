# KB-AI-009 前端全量页面（Build-UI / L2）

> 决策来源：技术方案 §12 D5=①（沿用 client/ 全量页面，按 ui-prototype 落地）；开发计划 Day13/15 可演示性。
> UI 基线：`F:/WorkBuddy/ai-knowledge-base-upgrade/ui-prototype/index.html`（6 视图 + 3 主题，默认 B 智识浅岩）。

## 背景与问题

- `client/` 目前只有健康检查页（App.vue 30 行），无路由、无布局、无业务页面。
- 后端 KB-AI-000~007 已提供 8 个 HTTP 端点（health/chat/chat-stream/search/eval/agent），但没有真实前端消费，演示靠 curl。
- D5 已拍板全量页面，需把原型 6 视图与 3 主题落地为 Vue 3 工程，并接真实后端 API（无 key 时走后端 Mock 降级）。

## 范围（SHALL）

1. 应落地 `ui-prototype` 的 6 个视图：工作台、知识库、文档管理、智能问答、模型与配置、管理后台；保留原型的信息结构、卡片/表格/标签与交互语义。
2. 应落地 3 套主题（A 曜石玻璃 / B 智识浅岩默认 / C 靛蓝秩序），切换即时生效并在会话内保持。
3. 智能问答页应接真实 `POST /api/chat`（非流式）与 `GET /api/chat/stream`（SSE：chunk/done/error），展示来源与 token 用量，支持停止生成。
4. Agent 任务面板应接 `POST /api/agent/call`、`GET /api/agent/pending/{threadId}`、`POST /api/agent/approve`、`GET /api/agent/checkpoint/{threadId}`，实现 pause→批准/拒绝→续跑的可视闭环。
5. 评估数据应接 `GET /api/eval/report`、`GET /api/eval/rerank-report`（管理后台展示 Hit Rate 与前后对比）。`POST /api/search` 已在 api/client.ts 封装但不在本 change 接 UI：前端无 embedding 能力生成 queryVector，且 `POST /api/chat` 契约不含来源字段；问答页来源区为演示结构，不伪装为真实检索结果。真实来源展示需后端扩展 chat 响应（范围外）。
6. 所有 API 契约字段必须与后端 DTO 逐字段一致（见 contract.md），不得猜字段。
7. 纯逻辑（SSE 解析、审批状态机、API 路径构造）应有可复跑的红灯→绿灯测试；UI 以 vue-tsc 零错误 + vite build 成功 + 原型结构对照验收。

## 非目标（明确不做）

- 不新增后端端点、不改后端 DTO（本 change 纯前端，契约已冻结）。
- 不做用户鉴权 UI（沿用后端 JWT，原型用户态为静态展示）。
- 不做文档上传的真实 multipart 落库（后端尚无上传端点，原型交互保留为演示提示）。
- 不做知识库/文档的增删改持久化（后端无对应端点）。
- 不 push、不打 tag、不发布。

## 验收（WHEN-THEN）

- WHEN 打开应用 THEN 侧边栏 6 导航项、顶栏 3 主题切换可用，默认 B 主题。
- WHEN 在问答页提交问题且后端可达 THEN 非流式返回 answer/provider/usage 并渲染；SSE 模式逐块追加文本，done 事件回填 totalTokens，可停止。
- WHEN Agent 调用触发写工具 THEN 面板显示待审批项，拒绝后不执行并回填 REJECTED，批准后继续执行。
- WHEN 打开管理后台 THEN 展示 eval/report 与 rerank-report 的真实数值。
- WHEN 运行 `vue-tsc --noEmit`、`npm run build`、纯逻辑测试 THEN 全部 exit 0。

## 任务类型与门禁裁剪

- type = Build-UI（原型/结构对照替代截图验收；无头环境无法真实截图，如实记未覆盖）。
- L2：G1→G2→G3→内环→G4→G4.5。
