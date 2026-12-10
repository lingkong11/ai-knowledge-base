# KB-AI-012 API 签名核验

本 change 不引入新第三方 API，全部复用既有签名。

## 复用签名（已核验）

| 签名 | 来源 | 核验方式 |
|---|---|---|
| `PromptRenderer.render(String, String) : LlmRequest` | KB-AI-001 | 源码 |
| `LlmPort.call(LlmRequest) : LlmResponse` | KB-AI-001 | 源码 |
| `RagQueryUseCase(BiFunction<FilterSpec,String,List<RetrievedChunk>>, PromptRenderer, LlmPort)` | KB-AI-010 | 源码 |
| `TenantResolver.currentTenantId(String) : String` | KB-AI-011 | 源码 |
| `AuthPrincipal.role() : TenantRole` | KB-AI-011 | 源码 record |
| `JdbcTemplate.query(String, RowMapper<T>, Object...)` | Spring JDBC 6.2 | 编译期校验 |

## 本 change 新增签名（编译期校验）

- `PromptSpecStore.findByCode(String) : Optional<StoredPromptSpec>`
- `PromptSpecStore.all() : List<StoredPromptSpec>`
- `PromptSpecStore.selectedCode(String) : Optional<String>`
- `PromptSpecStore.select(String, String) : void`
- `PromptSpecResolver.resolve(String tenantId) : PromptSpec`
- `PromptRenderer.render(PromptSpec, String, String) : LlmRequest`

上述签名由红灯测试编译失败与绿灯通过双重确认，无需额外 javap。

## 未覆盖

- 未接真实 PG；用 H2 验证 SQL 与种子。
- 每次渲染查库的性能未压测；demo 规模不覆盖。
