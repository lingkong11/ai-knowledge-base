# KB-AI-011 — 多租户用户体系

## 状态

type: Build-Change（L2，新增 identity context，收紧既有端点的鉴权边界）
branch: `feat/KB-AI-011`（dev@ddad28f）
stage: G1 → G2 → G3 规格冻结，待逐卡内环

## 授权

用户 2026-12-10 指令「需要设计多租户用户体系」，并在澄清中选定：JWT 登录 + 令牌解析租户；单租户 + ADMIN/MEMBER 角色。授权范围限于本 change 的 proposal/design/tasks。

## 范围

- T1 身份领域与登录用例：新增 `identity` context，domain 定义 `TenantRole` / `UserAccount` / `AuthPrincipal` / `UserStore` 端口；application 实现 `LoginUseCase`（校验密码、签发 JWT）；infrastructure 用 JDBC 读用户表、BCrypt 校验、JJWT 0.12.3 签发与解析。
- T2 租户来源收敛与端点保护：`SecurityConfig` 仅放行 `/api/health` 与 `/api/auth/login`；新增 `JwtAuthenticationFilter` 解析 Bearer token 并写入 `SecurityContext`；`TenantResolver` 从 principal 取 tenantId，业务端点不再信任请求体 tenantId。

## 非目标

- 不做注册、改密、刷新令牌、租户自助开通；用户由 SQL 种子初始化。
- 不做 RBAC 资源级权限（ADMIN/MEMBER 仅用于后续管理端点，本 change 不做方法级鉴权）。
- 不改前端页面；前端联调与登录页列为后续 change，`client/` 本 change 不动。
- 不改 RAG / Agent / 检索内部契约；只在 HTTP 边界把 tenantId 来源从请求体改为 principal。
- 不接真实 PG；本机无 PG daemon，用 H2 + MockMvc 验证。

## 验收（SHALL）

- **SHALL-1** 给定种子用户与正确口令，`POST /api/auth/login` 返回 JWT；错误口令返回 401，不泄露用户是否存在。
- **SHALL-2** JWT claims 至少含 userId、tenantId、role、exp；解析后 `AuthPrincipal` 字段与签发时一致；过期/篡改 token 被拒绝。
- **SHALL-3** 无 token 访问 `/api/search`、`/api/conversation/**`、`/api/agent/**` 返回 401；`/api/health` 与 `/api/auth/login` 无需 token 可用。
- **SHALL-4** 请求体 tenantId 与 token tenantId 不一致时以 token 为准，`FilterSpec.tenantId()` 取自 principal；构造出的 SQL 仍带租户下推。
- **SHALL-5** SSE 异步分发时过滤器重新执行，异步线程仍可解析 principal（`shouldNotFilterAsyncDispatch` 返回 false）。

## 依赖

- jjwt-api/impl/jackson 0.12.3 已在 `server/pom.xml`；签名经 `javap` 核验（见 api-verify.md）。
- Spring Security starter 已在依赖中；`SecurityConfig` 现有 permitAll 清单为本次改动基线。
- KB-AI-002/003 的 `FilterSpec` 构造器强制 tenantId 非空；本 change 只替换 tenantId 来源。
