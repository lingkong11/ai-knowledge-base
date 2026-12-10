# KB-AI-011 契约

## 1. HTTP

| 端点 | 请求 | 成功 | 失败 |
|---|---|---|---|
| `POST /api/auth/login` | `{"username":"string","password":"string"}` | 200 `{"token":"<jwt>","tokenType":"Bearer","expiresIn":7200000,"userId":"...","tenantId":"...","role":"ADMIN\|MEMBER"}` | 401 `{"error":"用户名或口令错误"}` |
| `GET /api/health` | 无 | 200，保持原样 | — |
| 其余 `/api/**` | `Authorization: Bearer <jwt>` | 原行为 | 401 `{"error":"未认证"}` |

## 2. JWT claims

| claim | 类型 | 说明 |
|---|---|---|
| `sub` | String | userId |
| `tenantId` | String | 租户，必填 |
| `role` | String | `ADMIN` 或 `MEMBER` |
| `iat` | Date | 签发时间 |
| `exp` | Date | 签发时间 + `jwt.expiration-ms`（默认 7200000） |

## 3. 领域类型

```java
enum TenantRole { ADMIN, MEMBER }
record UserAccount(String userId, String tenantId, String username, String passwordHash, TenantRole role, String status)
record AuthPrincipal(String userId, String tenantId, String username, TenantRole role)
interface UserStore { Optional<UserAccount> findByUsername(String username); }
interface TokenIssuer { String issue(AuthPrincipal principal); Optional<AuthPrincipal> parse(String token); }
```

## 4. 租户来源规则

- `TenantResolver.currentTenantId()` 只读 principal；principal 缺失时抛 `IllegalStateException`（由过滤器保证不会到达业务层）。
- `SearchController` / `ConversationController` / `AgentController` 构造 `FilterSpec` 时以 `TenantResolver` 结果为准，DTO 的 `tenantId` 字段不参与构造。
- `AgentCallRequest` / `AgentApproveRequest` 无 tenantId 字段，链路通过 principal 隐式携带。

## 5. 数据库

```sql
CREATE TABLE kb_user (
  id TEXT PRIMARY KEY,
  tenant_id TEXT NOT NULL,
  username TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  role TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'ACTIVE',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

种子：`t1/admin` 与 `t1/member`，口令见 `docs/docker/init.sql` 注释。
