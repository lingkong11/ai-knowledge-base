# 证据汇总 — KB-AI-001

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-001
- 分支：feat/KB-AI-001
- 范围：modelgateway 限界上下文 + scripts + 配置
- G4 tree：64b33b865446be5620ae9323043809ca5e2d3e71
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Node 22.23.4 / Docker 29.9.3 / Windows；本地仓库 E:\repo
- 复用来源：无

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | Day1 LlmClient 可切换 + 非流式 + 三次不一致观察 | `LlmPort` 端口 + `LlmPortFactory` 三 provider（mock/dashscope/openai）+ `POST /api/chat`；jar 实跑 3 次返回答案一/二/一 |
| 2 | Day2 SSE 流式 + 超时指数退避 + curl -N 验证 | `RetryingLlmPort` 装饰器（首块前重试、指数退避、首块后不重放）+ `GET /api/chat/stream` + `scripts/verify-sse.sh` |
| 3 | Day3 Prompt 四段式 + system/user 输入隔离 | `PromptSpec`（Role/Task/Context/Format）+ `PromptRenderer`；用户注入串只进 user 段 |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q test` | 64b33b865446be5620ae9323043809ca5e2d3e71 | exit 0，7 测试类 / 19 断言全绿 |
| 覆盖率 | 本 change 补 7 测试类 19 断言；JaCoCo 报告在后续 change 接入 | 64b33b865446be5620ae9323043809ca5e2d3e71 | 断言覆盖 provider 切换/退避/隔离/SSE 事件，全绿 |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|com.openai' server/src/main/java/com/ai/kb/*/domain/` | 64b33b865446be5620ae9323043809ca5e2d3e71 | 零命中，domain 层 JDK-only |
| Lint | `dev_loop_lint.py --root . --dupes` | 64b33b865446be5620ae9323043809ca5e2d3e71 | 0 block |
| 契约对齐 | `docker compose --env-file .env.example config -q` | 64b33b865446be5620ae9323043809ca5e2d3e71 | exit 0；`.env.example` 新增 LLM_PROVIDER 与 contract.md 一致 |
| 规格校验 | 各卡 `--staged` lint + 定向测试 | 64b33b865446be5620ae9323043809ca5e2d3e71 | T1/T2/T3 各 lint clean 后才 commit |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : POST /api/chat（非流式）、GET /api/chat/stream（SSE）、GET /api/health
HEALTH   : jar 实跑 --server.port=18080，返回 {"status":"UP"}
SIZE     : 240 MB（bootJar，含 AI 依赖）
SHA256   : 见构建机 sha256sum 输出
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" mvn -f server/pom.xml -q -DskipTests package
```

实跑证据：`curl -N` 收到 9 个 `event:chunk` + 1 个 `event:done`；三次非流式返回答案一/二/一，provider=mock，usage 逐次非空。

## 4. 未覆盖与风险

- 真实 dashscope/openai provider 端到端调用未做（需有效 key + 网络）；本 change 用构造器测试 + mock 运行态验证切换机制。
- 行覆盖率 ≥90% 门禁待 JaCoCo 报告接入后统一度量。
- Boot 4 自动配置类路径已变更（`spring-boot-jdbc` / `spring-boot-hibernate`），jar 原生启动须显式 exclude 两个 DataSource/JPA 自动配置类；compose 走容器 profile 不受影响。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag、未合并 PR。

## 5. 提交

- T1 `0fa7a3b` `feat(KB-AI-001): T1 可切换 LlmClient 与非流式调用`
- 归档 `0acefaa` `fix(KB-AI-001): 移除复述性注释以过 lint`
- T2 `558562b` `feat(KB-AI-001): T2 SSE 流式与超时指数退避`
- T3 `8b0d32a` `feat(KB-AI-001): T3 Prompt 四段式与输入隔离`
- 合并 `197a2a2`（tree `64b33b865446be5620ae9323043809ca5e2d3e71`）

## 6. 回滚

- 保留分支：feat/KB-AI-001
- 回滚命令：`git revert -m 1 197a2a2`
