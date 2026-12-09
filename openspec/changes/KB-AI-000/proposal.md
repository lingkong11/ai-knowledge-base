# KB-AI-000 Proposal — 从零骨架与依赖核验

## 状态
- type: Build-Feature（Bootstrap）
- change: KB-AI-000
- 基线分支: dev（orphan，无历史）
- 实现分支: feat/KB-AI-000
- 阶段: G1 规格（用户已确认「方案总体结构没问题；进入 KB-AI-000」= A 级语义接受）

## Why
旧 `dev`（归档为 `archive/dev-legacy-20261209`）未按 spring-ai-alibaba 标准 API 实现。新分支从零搭建，第一步必须证明：标准依赖可拉取、关键 builder 签名可核验、DDD 包骨架与编排配置可启动。否则后续 15 天卡片建立在猜测的 API 上。

## What Changes
1. `server/pom.xml`：Boot 4.2.0 + Spring AI 2.1.0 + SAA 2.1.0.1（SAA BOM + Extensions BOM）+ 业务依赖；版本全部来自 BOM，不硬编码。
2. 依赖核验证据：`mvn dependency:go-offline` 拉取成功；`javap` 核验 `ChatClient` / `DashScopeChatModel` / `EmbeddingModel` / `ReactAgent` 等关键类签名，产出 `openspec/changes/KB-AI-000/api-verify.md`。
3. DDD 包骨架：8 个限界上下文目录 + 启动类 + 一个可启动的上下文冒烟测试；**domain 层不依赖 Spring / SDK**。
4. `.env.example`、`application.yml`、`docker-compose.yml`（pgvector + MinIO + server + client，healthcheck + env_file）、`init.sql`、`client` 最小 Vue3 骨架、README 骨架。

## Capabilities
- New: 标准 SAA 依赖基线、可启动的后端骨架、可校验的 compose 编排、密钥外置配置。
- Changed: 无（全新分支）。
- Removed: 无。

## Non-Goals（明确不做）
- 不实现 Day1–Day15 任何业务能力（LlmClient/SSE/Prompt/入库/检索/Agent 等均在 KB-AI-001 起）。
- 不引入旧 dev 的任何代码；不 push；不打 tag；不合并 PR。

## Acceptance Criteria（可测试）
1. `mvn -f server/pom.xml -q -DskipTests package` exit 0。
2. `mvn -f server/pom.xml -q test` exit 0，包含 `ApplicationContextStartupTest`（无外部依赖可加载上下文）。
3. `javap` 核验报告存在且列出 4+ 关键类的真实签名；pom 版本与 BOM 一致。
4. `docker compose --env-file .env.example config` exit 0，4 服务，pgvector 镜像生效。
5. `cd client && npm run build` exit 0。
6. `dev_loop_lint.py --root . --staged` 零 block。
7. `git status` 干净（提交后）；工作树无 `.env` 明文入库。

## Impact
- 契约：`.env.example` 键名表、`application.yml` 占位符、compose 服务/端口 → 见 `contract.md`。
- 依赖交通信：无跨仓。

## Risks
- 本地 `~/.m2` 无 SAA 缓存，需联网；TLS 代理证书需 `-Dmaven.wagon.http.ssl.insecure=true`（或等效）绕开。
- Boot 4.2.0 下 starter 自动配置可能因缺 key 启动失败 → 骨架阶段只引入 starter 但用 `demo key` 占位 + `ApplicationContextStartupTest` 验证；真实 Mock 降级在 KB-AI-001 实现。

## Approval
- gate: G1 | by: 用户 | channel: 会话 | at: 2026-12-09 | quote: 「方案总体结构没问题；进入KB-AI-000」| scope: 整体优化方案 v2 + 进入骨架 change
