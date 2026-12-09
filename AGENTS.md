# AGENTS.md — AI 智能知识库系统

> 本文件是该仓库唯一通用流程文档：任何工具（WorkBuddy / CodeBuddy / Claude / Codex）先读这里。
> 通用判断见 `develop-loop-skill`；`openspec/` 只放规格与变更；不创建 `CODEBUDDY.md`。

## 1. 项目画像

| 字段 | 值 |
|---|---|
| 项目名 | AI 智能知识库系统（ai-knowledge-base） |
| 主仓库根 | `E:/workspace/ai-knowledge-base` |
| 关联仓库 | 无 |
| change 根 | `openspec/changes/`（本轮使用；proposal/design/tasks 落在 `F:/WorkBuddy/ai-knowledge-base-upgrade/` 的交付副本） |
| 看板 / 任务系统 | 会话 TaskList（本地）+ `openspec/changes/<id>/tasks.md` |
| 集成分支 | `dev` |
| 特性分支 | `feat/<change-id>` |
| 交付物路径 | `server/target/knowledge-base-1.0.0.jar`；`client/dist/`；`F:/WorkBuddy/ai-knowledge-base-upgrade/` |
| 文档根 | README.md（唯一权威部署入口）；docs/；F:/WorkBuddy/ai-knowledge-base-upgrade/ |

## 2. 命令

| 用途 | 命令 | 备注 |
|---|---|---|
| 静态分析 / 编译 | `mvn -f server/pom.xml -q -DskipTests package` | JDK 17 必须；退出码 0 |
| Lint | `python C:/Users/Administrator/.workbuddy/skills/develop-loop-skill/scripts/dev_loop_lint.py --root . --staged` | 提交前零 block；收口加 `--dupes` |
| 定向测试 | `mvn -f server/pom.xml test -Dtest=<TestClass>` | 占位符 `<TestClass>` |
| 全量测试 | `mvn -f server/pom.xml test` | 当前无测试源，新增测试后生效 |
| 前端构建 | `cd client && npm run build` | Node 22 可用 |
| 组合编排校验 | `docker compose config` | 需根目录 `.env` 或 `--env-file .env.example` |
| 构建 | `mvn -f server/pom.xml -DskipTests package` + `cd client && npm run build` | 无单一入口脚本 |

## 3. 覆盖率（每模块各自统计）

| 模块 | 阈值 | 统计范围 | 排除项 |
|---|---|---|---|
| Server | ≥90%（目标；存量无测试，分阶段达成） | `server/src/main/java/**` | entity / dto / config / 启动类（pom JaCoCo 已排除） |
| Web | 目标 ≥60%（原型阶段不设硬门禁） | `client/src/**` | 无测试框架 |

## 4. 门禁与审批

- G1/G2/G3 已由用户在 2026-12-09 以「按推荐来」语义接受（scope：整体优化方案 v1 的 D1–D4 推荐；channel：会话）。
- G4 完成：编译 + 定向/全量测试 + lint 零 block + 契约对齐 + 证据。
- G4.5：本地 `--no-ff` 合并到 `dev`（B 级，用户「按推荐来」+ 长期开发分支约定覆盖）；**不 push**。
- G5：发布需用户明确确认；AI 不执行生产发布。

## 5. 任务与提交

- 一卡一 commit：`<type>(<change-id>): T<n> <一句话>`；只 add 本卡文件。
- 卡级只跑定向 + 影响面；G4 跑全量。

## 6. 测试策略

- 新增行为必须有断言测试；禁止删/跳过/空测试。
- 测试输入排除路径：`docs/**`、`openspec/**`、`*.md`、`F:/WorkBuddy/**`。
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Node 22.23.4 / Windows。

## 7. 契约边界

| 边界 | 内容 | 验证方式 |
|---|---|---|
| SSE `/api/chat/stream-query` | `event: start/sources/chunk/done/error` + JSON data | WebClient 真流式 + 前端解析 smoke |
| 模型配置 `/api/admin/model-config` | provider/key masked/url/model/dim | GET/PUT + 双 provider 切换 |
| compose 环境变量 | `.env` → server env_file；端口 8080 统一 | `docker compose config` + health |

## 8. 环境坑

| 现象 | 规避动作 |
|---|---|
| Spring Boot 不自动读 `.env` | 原生启动先 `. .\scripts\load-env.ps1`；compose 用 `env_file` |
| 容器内 datasource 用 localhost 会连不上 | 用 `${SPRING_DATASOURCE_URL}` 默认 `jdbc:postgresql://postgres:5432/...` |
| server 端口 8080/8081 冲突 | 统一 8080（application.yml / Dockerfile / nginx 一致） |
| SSE 被 nginx 缓冲 | `/api` location 加 `proxy_buffering off` |
| docker-compose.yml / .env.example 完整读取受安全校验拦截 | 用 `grep` 提取键名与服务名，改文件用精确 Edit 不整读 |

## 9. 安全边界

- 不 push、不 merge PR、不打 tag、不部署生产、不把任务移到 done。
- 不读写密钥明文、`.env*` 内容入库；Secret 不进 prompt/卡/日志。
- 失败两次就停：`blocked` + 证据 + 需要谁做什么。

## 10. 工具指针

| 工具 | 入口 |
|---|---|
| develop-loop-skill | 读本文件作为项目画像 |
| WorkBuddy / CodeBuddy | 自动加载本文件；不创建 `CODEBUDDY.md` |
| Claude | `CLAUDE.md` 指向本文件 |

## 11. 变更记录

- 2026-12-09 创建画像（配合 KB-OPT-001～005 实施）。
