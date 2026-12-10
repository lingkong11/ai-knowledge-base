# KB-AI-012 卡表

## T1 端口、JDBC 适配器与预设种子

- Change / Spec: KB-AI-012 / contract.md §1 §3 §4
- 目标：`PromptSpecStore` + `JdbcPromptSpecStore` + `prompt_spec` / `kb_tenant` 表 + 3 预设。
- 范围：`modelgateway/domain/{StoredPromptSpec,PromptSpecStore}.java`、`modelgateway/infrastructure/JdbcPromptSpecStore.java`、`docs/docker/init.sql`。
- 不做：渲染接线与管理端点（T2）。
- 测试先行：`JdbcPromptSpecStoreTest`（H2 三预设、更新即生效、租户选择、空返回）——红灯 exit 1。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='JdbcPromptSpecStoreTest' test` exit 0；lint staged 零 block。
- DoD：绿灯 + 契约 §1/§3/§4 对齐 + commit `feat(KB-AI-012): T1 …`。
- 依赖：无。

## T2 解析器、渲染接线与管理端点

- Change / Spec: KB-AI-012 / contract.md §2 §5
- 目标：`PromptSpecResolver` + `PromptRenderer.render(spec,...)` + Chat/RAG 接线 + 管理端点。
- 范围：`modelgateway/application/PromptSpecResolver.java`、`modelgateway/domain/PromptRenderer.java`、`modelgateway/application/ChatUseCase.java`、`conversation/application/RagQueryUseCase.java`、`modelgateway/infrastructure/PromptGatewayConfig.java`、`modelgateway/interfaces/{PromptSpecController,PromptSpecDtos}.java`、相关测试。
- 不做：缓存、版本管理、UI。
- 测试先行：`PromptSpecResolverTest`（降级/租户选择/空文案）、`PromptRendererDynamicTest`（system 段 role 切换）、`PromptSpecControllerTest`（GET/PUT/403/400）——红灯 exit 1。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='PromptSpecResolverTest,PromptRendererDynamicTest,PromptSpecControllerTest' test` exit 0。
- DoD：绿灯 + 契约 §2/§5 对齐 + lint staged 零 block + commit `feat(KB-AI-012): T2 …`。
- 依赖：T1；KB-AI-011 的 `TenantResolver`。

## G4 收口

- 全量测试 + domain import 检查 + lint staged/dupes + 契约对齐 + evidence（tree/环境/覆盖率/未覆盖）。
- 本地 `--no-ff` 合并回 `dev`，不 push。

每卡内环：测试先行→实现→定向→analyze→lint 零 block→commit→in_review。
