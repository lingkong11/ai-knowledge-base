# KB-AI-014 — 硬编码字符串治理

## 状态

type: Transform-Refactor（L2，行为不变的字符串归类，横切多个 context）
branch: `feat/KB-AI-014`（待开出）
stage: G1 规格冻结，待 G2/G3

## 授权

用户 2026-12-10 指令「整理一下凡是代码中写死的字符串，需要定义枚举或常量或配置化」，并在澄清中选定：业务语义全治理（日志模板、SQL 片段、JSON key 排除）。

## 范围

- T1 枚举化：有限状态字符串→枚举，含审批动作（approve/reject）、文档状态（ACTIVE/PENDING）、provider 名（mock/dashscope/openai/deepseek）、断点 provider（postgres/memory）、trace 节点（HTTP/RETRIEVAL/LLM/TOOL）。
- T2 常量化与配置化：工具名（`kb_search` / `leave_apply`）、端点路径、prompt 段落标签、重复错误消息→常量；provider base url、模型名、预算阈值等环境相关值→配置属性。
- T3 防回归：新增 `scripts/check-hardcoded-strings.py` 扫描 `server/src/main/java`，对白名单外的业务语义字面量报错；纳入 lint staged 前置检查。

## 非目标

- 不治理日志模板字符串（SLF4J `{}` 占位串）、SQL 片段、JSON 字段名、测试夹具数据。
- 不改任何对外 HTTP 契约字段值、数据库已有行的字符串值。
- 不做 i18n / 多语言。
- 不做前端 `client/` 的硬编码治理（另卡）。

## 验收（SHALL）

- **SHALL-1** 审批动作、文档状态、provider、trace 节点在 backend 代码中只以枚举出现，不再用裸字符串比较。
- **SHALL-2** 工具名与端点路径集中到常量类，业务代码不重复写 `"leave_apply"` / `"/api/..."` 字面量。
- **SHALL-3** 重构前后接口返回、SQL 行为、Prompt 渲染结果逐字节一致（表征测试）。
- **SHALL-4** 扫描脚本对白名单外新增的业务语义字符串返回非零退出码；对现有代码返回零。

## 依赖

- KB-AI-011/012/013 完成后再做，避免横切冲突。
- 既有 `docs/docker/init.sql` 的字符串值保持兼容，不改已有数据。
