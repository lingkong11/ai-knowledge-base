# KB-AI-011 方案

## 选型

- **用户存储**：`kb_user` 表（id / tenant_id / username / password_hash / role / status / created_at），JdbcTemplate 直读；不引入 Spring Data UserDetailsService 体系，避免与既有 DDD 分包冲突。
- **口令**：Spring Security `BCryptPasswordEncoder`，seed SQL 写死 bcrypt 摘要，口令明文只出现在文档演示说明。
- **令牌**：JJWT 0.12.3 HS256；`Jwts.builder().subject(userId).claim("tenantId", ...).claim("role", ...).issuedAt(...).expiration(...).signWith(secretKey).compact()`；解析用 `Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload()`。
- **密钥**：`JWT_SECRET` 环境变量，至少 32 字节；为空时本地开发使用固定开发密钥并在启动日志告警，测试用独立属性覆盖。
- **租户来源**：`TenantResolver.currentTenantId()` 从 `SecurityContextHolder` 的 `AuthPrincipal` 读取；controller 层不再读请求体 tenantId。DTO 保留 tenantId 字段兼容旧客户端，但服务端忽略。

## 模块边界

```
identity/domain     TenantRole(enum), UserAccount(record), AuthPrincipal(record), UserStore(port), TokenIssuer(port)
identity/application LoginUseCase, TenantResolver
identity/infrastructure JdbcUserStore, BcryptPasswordVerifier, JwtTokenIssuer, IdentityConfig, JwtAuthenticationFilter
identity/interfaces AuthController, AuthDtos
shared/infrastructure SecurityConfig（收紧）
```

domain 层 JDK-only；`AuthPrincipal` 不依赖 Spring Security 类型。

## 契约

见 `contract.md`。

## 状态与错误

| 场景 | HTTP | 处理 |
|---|---|---|
| 口令错误 / 用户不存在 | 401 | 同一错误文案，避免用户枚举 |
| 无 token / 格式错误 | 401 | 过滤器返回 JSON 错误体 |
| token 过期 / 签名不符 | 401 | JJWT 异常统一转 401 |
| 用户 status != ACTIVE | 401 | 登录拒绝，不签发 |

## 测试策略

- 领域/应用：纯 JUnit + 假 `UserStore` / `TokenIssuer`，覆盖口令正确/错误/禁用用户、claims 往返、过期与篡改。
- 过滤器：MockMvc + H2，断言 401 与异步分发后 principal 可读。
- 端点保护：MockMvc 逐端点断言 401/放行；用 `@WithMockUser` 注入 principal 断言 tenantId 来源。

## 风险与回滚

- 风险：既有 controller 测试全部通过 permitAll，收紧后需统一补 token；本 change 同步修改测试夹具。
- 风险：`JWT_SECRET` 默认空导致 HS256 弱密钥异常；提供测试属性与开发默认值，NFR 记录。
- 回滚：`git revert -m 1 <merge>`；保留 `feat/KB-AI-011` 分支。
