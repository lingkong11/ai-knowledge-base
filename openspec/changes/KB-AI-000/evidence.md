# KB-AI-000 G4 证据汇总

> 日期：2026-12-09 · 环境：JDK 17.0.10 / Maven 3.9.6 / Node 22.23.4 / Docker 29.9.3 / Windows
> 本地仓库：`E:\repo` · TLS 绕开：`-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true`

## 1. Commit 记录

| commit | 内容 |
|---|---|
| `7da9a56` | 初始化 dev 基线 - 项目规约与 change 规格（root commit，使 `--no-ff` 合并可行） |
| `d2470ae` | T1 依赖核验与 DDD 包骨架 |
| `a7aea7a` | T2 配置与编排骨架 |

分支：`feat/KB-AI-000`（从 orphan `dev` 拉出）

## 2. 验证命令与结果

| 项 | 命令 | 结果 |
|---|---|---|
| 依赖拉取 | `mvn -f server/pom.xml -q dependency:go-offline` | exit 0 |
| 后端编译 | `mvn -f server/pom.xml -q -DskipTests compile` | exit 0 |
| 后端测试 | `mvn -f server/pom.xml -q test` | exit 0（1 测试类：ApplicationContextStartupTest，health 端点 200） |
| 后端打包 | `mvn -f server/pom.xml -q -DskipTests package` | exit 0，`server/target/knowledge-base-1.0.0.jar` |
| 前端构建 | `cd client && npm run build` | exit 0，vite 6.4.6，dist 产物 |
| 编排校验 | `docker compose --env-file .env.example config -q` | exit 0，4 服务 |
| lint（staged） | `dev_loop_lint.py --root . --staged` | clean（T1/T2 各一次） |
| lint（dupes） | `dev_loop_lint.py --root . --dupes` | clean |
| DDD 分层 | `grep` domain 层 import 框架/SDK | PASS：零命中 |
| 密钥外置 | `git ls-files \| grep '\.env$'` | PASS：`.env` 未入库 |

## 3. 发现并修复的问题（证据链）

| # | 现象 | 根因 | 修复 | 复验 |
|---|---|---|---|---|
| 1 | 启动测试 `Failed to instantiate OpenAiAudioSpeechModel: At least one credential source must be specified` | `spring-ai-starter-model-openai` 自动配置音频模型 Bean，缺 key 即失败 | 改用纯库 `spring-ai-openai:2.1.0`（非 starter），无自动配置 Bean | `mvn test` exit 0 |
| 2 | 健康端点返回 401 | Spring Security 默认拦截所有请求 | 新增 `SecurityConfig` 仅放行 `/api/health` | `mvn test` 端点 200，exit 0 |
| 3 | lint DL021 ×2 | Javadoc 中 `</p>` 被判为注释掉的代码 | 移除 HTML 标签 | lint clean |
| 4 | 无根 orphan 分支无法 `--no-ff` 合并 | 空历史分支无 merge base | 先建 root commit `7da9a56` | 合并可行 |

## 4. API 核验
见 `api-verify.md`（javap 实测 6 类签名）。关键修正：`DashScopeChatModel` 无 `builder()`，走 `DashScopeApi.builder()` + 构造器注入。

## 5. 契约对齐
`.env.example` 29 个键，与 `contract.md` §1 键名表一致；`application.yml` 全部 `${KEY:default}`；compose 4 服务 + healthcheck + env_file + pgvector 镜像；nginx SSE 不缓冲配置就位。

## 6. 未覆盖 / 后续
- 未做容器运行态 smoke（需真实镜像下载与 DB/MinIO 联调）；G5 发布前由用户在本地环境验证。
- 覆盖率门禁：骨架阶段仅 1 冒烟测试，行覆盖率不作 ≥90% 要求；KB-AI-001 起按模块递进补齐。
- 业务能力（LlmClient/SSE/Prompt/入库/检索/Agent）全部在 KB-AI-001 起实现，本 change 不含。
