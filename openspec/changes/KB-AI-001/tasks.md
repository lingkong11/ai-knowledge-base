# KB-AI-001 Tasks

## T1 — 可切换 LlmClient 与非流式调用（Day1）

- 目标：provider 切换 + `POST /api/chat` 非流式 + 3 次不一致观察。
- 范围：`modelgateway/{domain,application,infrastructure,interfaces}`、`application.yml`、`.env.example`、`SecurityConfig`。
- 测试先行：`LlmPortFactoryTest`、`MockLlmAdapterTest`、`ChatControllerTest#chatReturnsAnswerAndUsage`。
- 实现：`LlmRequest/LlmResponse/TokenUsage/LlmPort/LlmStreamSink`；`LlmProperties/LlmPortFactory/SpringAiLlmAdapter/MockLlmAdapter`；`ChatUseCase`；`ChatController`。
- 命令：`mvn -f server/pom.xml -q test -Dtest='LlmPortFactoryTest,MockLlmAdapterTest,ChatControllerTest'`；lint staged。
- DoD：3 provider 可切换；无 key 启动成功；usage 非空；commit `feat(KB-AI-001): T1 ...`。

## T2 — SSE 流式与超时指数退避（Day2）

- 目标：真流式 + 首块超时 + 首块前指数退避 + `curl -N` 验证脚本。
- 范围：`RetryingLlmPort`、`SpringAiLlmAdapter` 超时、`ChatController#stream`、`scripts/verify-sse.sh`。
- 测试先行：`RetryingLlmPortTest`、`ChatControllerTest#streamEmitsChunks`。
- 命令：`mvn -f server/pom.xml -q test -Dtest='RetryingLlmPortTest,ChatControllerTest'`；lint staged。
- DoD：首块前重试计数与退避可断言；首块后不重试；SSE 事件 `chunk/done/error`；脚本存在；commit `feat(KB-AI-001): T2 ...`。

## T3 — Prompt 四段式与输入隔离（Day3）

- 目标：Role/Task/Context/Format 模板 + system/user 分隔 + 注入隔离断言。
- 范围：`PromptSpec`、`PromptRenderer`、`ChatUseCase` 接线、`learning-notes.md`、`contract.md` 同步。
- 测试先行：`PromptRendererTest`（用户内容不进 system）、`ChatUseCaseTest`（传给端口的 system/user 分离）。
- 命令：`mvn -f server/pom.xml -q test -Dtest='PromptRendererTest,ChatUseCaseTest'`；lint staged。
- DoD：四段齐备；注入串只在 user；学习文档含 3 天讲解要点；commit `feat(KB-AI-001): T3 ...`。

## G4 — 收口

- 全量：`mvn test`、`mvn -DskipTests package`、`docker compose config -q`、lint `--dupes`、domain import 检查、契约对齐、evidence.md。
- 合并：本地 `--no-ff` 到 `dev`，不 push。
