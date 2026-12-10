# KB-AI-010 卡表

## T1 RAG 带来源回答编排

- 目标：`RagQueryUseCase` + `ContextBuilder` + domain，带来源回答、空检索降级。
- 范围文件：`conversation/domain/{SourceRef,RagAnswer,ContextBuilder}.java`、`conversation/application/RagQueryUseCase.java`、`conversation/infrastructure/ConversationConfig.java`（本卡只注册 RagQueryUseCase）。
- 测试先行：`ContextBuilderTest`（编号/空降级）、`RagQueryUseCaseTest`（context 注入、来源逐字段、usage 映射、空 sources）——红灯 exit 1。
- 验证：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='ContextBuilderTest,RagQueryUseCaseTest' test` exit 0；lint staged 零 block；domain JDK-only。
- DoD：绿灯 + 契约 §1/§2 对齐 + commit `feat(KB-AI-010): T1 …`。

## T2 一问一办端到端编排与端点

- 目标：`OneShotQueryUseCase` + 两个 REST 端点，串 RAG 与 Agent 写工具 pause。
- 范围文件：`conversation/application/{OneShotResult,OneShotQueryUseCase}.java`、`conversation/interfaces/{ConversationDtos,ConversationController}.java`、`conversation/infrastructure/ConversationConfig.java`、`shared/infrastructure/SecurityConfig.java`。
- 测试先行：`OneShotQueryUseCaseTest`（调用顺序、pause 结果、threadId 透传）、`ConversationControllerTest`（200/400、字段结构、one-shot 后可查 pending）——红灯 exit 1。
- 验证：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='OneShotQueryUseCaseTest,ConversationControllerTest' test` exit 0；lint staged 零 block。
- DoD：绿灯 + 契约 §2/§3/§4 对齐 + commit `feat(KB-AI-010): T2 …`。

## G4 收口

- 全量测试 + domain import 检查 + lint staged/dupes + 契约逐字段对齐 + evidence（tree/环境/覆盖率/未覆盖）。
- 本地 `--no-ff` 合并回 `dev`，不 push；同步 guide K13 状态。

每卡固定流程：按 develop-loop 内环规则（测试先行→实现→定向→analyze→lint 零 block→commit→in_review），规则 id 见 skill `lint/rules.json` 与流程主干 §4。
