# KB-AI-012 — PromptSpec 角色动态配置化

## 状态

type: Build-Change（L2，改 PromptSpec 来源与装配，跨 modelgateway / conversation）
branch: `feat/KB-AI-012`（KB-AI-011@4807a46）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 授权

用户 2026-12-10 指令「PromptSpec 中角色支持动态配置化，保存在数据库中，预设 3 种描述」，并在澄清中选定：全局 3 预设 + 租户可选其一。

## 范围

- T1 prompt_spec 领域端口与 JDBC 适配器：新增 `prompt_spec` 表与 3 条预设（KB_ASSISTANT / SUPPORT_AGENT / TECH_WRITER）；`PromptSpecStore` 端口 + `JdbcPromptSpecStore`，按 code 加载；未命中返回 default。
- T2 租户选择与渲染接线：`tenant.prompt_spec_code` 配置；`PromptSpecResolver` 按 principal 的 tenantId 取租户选择；`PromptRenderer` 改为每次渲染接受 `PromptSpec`；ChatUseCase / RagQueryUseCase 用解析器取 spec；管理端点 `GET /api/prompt-specs`、`PUT /api/prompt-specs/current`。

## 非目标

- 不做 Prompt 管理后台 UI、版本历史、灰度发布、A/B 测试。
- 不改四段式模板结构与隔离规则；只替换 role/task/contextLabel/format 的来源。
- 不改模型端口与 Agent 编排。
- 不做租户自助开通；租户配置由 SQL/管理端点维护。

## 验收（SHALL）

- **SHALL-1** 数据库有 3 条预设；`PromptSpecStore.findByCode` 返回对应四段文案；未知 code 返回 empty。
- **SHALL-2** 租户选择 code 后，`ChatUseCase.chat` 与 `RagQueryUseCase.answer` 渲染的 system 段含该预设 role，且未选择时落到 KB_ASSISTANT。
- **SHALL-3** 修改数据库 description 后无需重启，下一次渲染使用新文案。
- **SHALL-4** 无 principal（测试无鉴权模式）使用默认预设；管理端点仅 ADMIN 可写，MEMBER 写返回 403。
- **SHALL-5** 预设文案为空或租户引用未知 code 时降级到默认，不抛异常到业务层。

## 依赖

- KB-AI-011 的 `TenantResolver` 与 `AuthPrincipal`。
- KB-AI-001 的 `PromptRenderer` / `LlmRequest`，契约不变。
- KB-AI-010 的 `RagQueryUseCase` 构造器需扩展；旧构造器保留兼容既有测试。
