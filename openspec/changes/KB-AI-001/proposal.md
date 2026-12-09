# KB-AI-001 Proposal — Day1–3 模型链路与 Prompt 模板

> 类型：Build-Feature · 级别：L2（3 卡，新增 HTTP/SSE 契约） · 基线：`dev` @ 88b03b8
> 门禁依据：用户在 2026-12-09 确认「方案总体结构没问题」并指示进入 KB-AI-000/001；`开发计划-v2.md` §4 已冻结本 change 的卡划分，按 A 级语义接受记录（gate=G1/G2/G3, by=用户, channel=会话, at=2026-12-09, quote=“方案总体结构没问题；进入KB-AI-000”+“下一步 KB-AI-001”, scope=技术方案-v2 与开发计划-v2 §4）。

## 1. 范围（SHALL）

1. 系统 SHALL 通过配置 `llm.provider`（`mock`/`dashscope`/`openai`）切换模型实现，业务代码不感知 provider。
2. 系统 SHALL 使用标准 `ChatClient` 调用真实模型（dashscope/openai），禁止手写模型 HTTP 请求。
3. `POST /api/chat` SHALL 返回非流式回答与真实 token 用量（mock 返回合成用量并标明 provider）。
4. `GET /api/chat/stream` SHALL 返回 `text/event-stream`，逐块推送 `chunk` 事件，结束时推送 `done` 事件。
5. 流式调用 SHALL 有单块超时；首块前失败 SHALL 按指数退避重试，首块后失败 SHALL 只发 `error` 事件，禁止静默重放已发送内容。
6. Prompt SHALL 由 Role/Task/Context/Format 四段式生成；用户问题 SHALL 只进入 user 消息，不得拼接进 system 消息。
7. 以上行为 SHALL 有断言测试；`curl -N` 验证脚本可执行。

## 2. 非目标

- 不接 RAG / 检索 / Agent / Tool Calling（KB-AI-002 起）。
- 不实现 JWT 登录；为便于 curl 验证，骨架阶段仅放行 `/api/chat/**`（后续 change 收紧）。
- 不引入 Rerank、Embedding 实调用、数据库实体。
- 不 push、不打 tag、不部署。

## 3. 验收

- `mvn -f server/pom.xml test` exit 0；新增测试全部有断言、无跳过。
- `mvn -f server/pom.xml -q -DskipTests package` exit 0。
- `docker compose --env-file .env.example config -q` exit 0。
- `dev_loop_lint.py --root . --staged` 与 `--dupes` 零 block。
- domain 层零 Spring/SDK/JPA import。
- 证据：3 次同问观察记录、`curl -N` 首块与逐块到达说明、卡报告与 G4 evidence。

## 4. 教学产出

`learning-notes.md`：Day1 标准抽象与 LLM 非确定性；Day2 真流式与韧性；Day3 四段式 Prompt 与注入隔离。
