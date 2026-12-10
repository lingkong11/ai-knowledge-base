# KB-AI-011 卡表

## T1 身份领域、登录用例与 JWT

- Change / Spec: KB-AI-011 / contract.md §2 §3 §5
- 目标：新增 identity context，`LoginUseCase` + `JwtTokenIssuer` + `JdbcUserStore` + BCrypt，种子用户。
- 范围：`identity/**`、`docs/docker/init.sql`、`application.yml` jwt 段、`scripts/load-env.ps1` 无需改。
- 不做：过滤器与端点保护（T2）；前端。
- 测试先行：`LoginUseCaseTest`（正确/错误/禁用）、`JwtTokenIssuerTest`（claims 往返/过期/篡改）、`JdbcUserStoreTest`（H2 查用户）——红灯 exit 1。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='LoginUseCaseTest,JwtTokenIssuerTest,JdbcUserStoreTest' test` exit 0；lint staged 零 block。
- DoD：绿灯 + 契约 §2/§3/§5 对齐 + commit `feat(KB-AI-011): T1 …`。
- 依赖：无。

## T2 租户来源收敛与端点保护

- Change / Spec: KB-AI-011 / contract.md §1 §4
- 目标：`JwtAuthenticationFilter` + `TenantResolver` + `SecurityConfig` 收紧；三个 controller 改用 principal tenantId。
- 范围：`identity/infrastructure/JwtAuthenticationFilter.java`、`identity/application/TenantResolver.java`、`shared/infrastructure/SecurityConfig.java`、`retrieval/interfaces/SearchController.java`、`conversation/interfaces/ConversationController.java`、`agent/interfaces/AgentController.java`、相关测试。
- 不做：改业务 use case 签名；方法级 RBAC。
- 测试先行：`TenantResolverTest`、`JwtAuthenticationFilterTest`、`SecurityAccessTest`、三个 controller 测试补 token——红灯 exit 1。
- 验证命令：`mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='TenantResolverTest,JwtAuthenticationFilterTest,SecurityAccessTest,SearchControllerTest,ConversationControllerTest,AgentControllerTest,AgentApprovalControllerTest' test` exit 0。
- DoD：绿灯 + 契约 §1/§4 对齐 + lint staged 零 block + commit `feat(KB-AI-011): T2 …`。
- 依赖：T1。

## G4 收口

- 全量测试 + domain import 检查 + lint staged/dupes + 契约逐字段对齐 + evidence（tree/环境/覆盖率/未覆盖）。
- 本地 `--no-ff` 合并回 `dev`，不 push。

每卡按 develop-loop 内环：测试先行→实现→定向→analyze→lint 零 block→commit→in_review。
