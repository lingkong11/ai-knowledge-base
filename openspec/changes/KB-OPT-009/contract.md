# KB-OPT-009 契约冻结：模型配置只读状态端点

## 1. 背景与范围

`ChatView.vue` 为显示"演示模式"徽标调用 `GET /api/admin/model-config`，该端点受
`SecurityConfig` 的 `/api/admin/** → hasRole(ADMIN)` 与 Controller 类级
`@PreAuthorize` 双重保护，普通用户必然 403。

**本 change 只做**：新增一个所有已认证用户可读的模型配置**状态**端点，供问答页判断演示模式。

**非目标**：
- 不放开管理端配置端点的写权限（PUT/POST/test 仍仅 ADMIN）。
- 不向普通用户暴露 API URL、模型名、密钥掩码等部署细节。
- 不改变管理端既有 GET 的字段与行为。

## 2. 契约（冻结）

### 端点

`GET /api/model-config/status`

- 认证：任意已登录用户（`anyRequest().authenticated()` 默认规则，无需 ADMIN）。
- 响应体：`ApiResponse<Map<String, Object>>`，HTTP 200。

字段（全部必有，缺值用空串/布尔值）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `llmProvider` | string | LLM provider 标识，如 `deepseek`/`dashscope`/`mock` |
| `llmKeyConfigured` | boolean | 是否配置了 LLM 密钥 |
| `demoMode` | boolean | `!llmKeyConfigured || "mock".equals(llmProvider)` |

**明确不返回**：`llmApiUrl`、`llmModel`、`embedding*`、`*ApiKeyMasked`。

### 前端

- `modelConfigApi.status()` → `GET /model-config/status`。
- `ChatView.loadModelStatus()` 改用 status；保留 catch 兜底（失败按"已配置"处理）。
- `SettingsView` 仍使用 `modelConfigApi.get()`（ADMIN）。

### 兼容性

- 旧字段 `llmKeyConfigured` 保留同名，前端判断逻辑无需改动。
- 管理端契约不变。

## 3. 验收（WHEN-THEN）

1. **WHEN** 普通 USER 调用 `GET /api/model-config/status` **THEN** 200 且只含 3 个冻结字段。
2. **WHEN** 匿名调用该端点 **THEN** 401/403（沿用全局认证规则）。
3. **WHEN** 普通 USER 调用 `GET /api/admin/model-config` **THEN** 仍 403（权限不回退）。
4. **WHEN** LLM 密钥未配置或 provider 为 mock **THEN** `demoMode=true`；否则 `false`。
5. **WHEN** 未认证访问设置页接口 **THEN** 行为不变。

## 4. 测试策略

- `ModelConfigStatusTest`（service 层）：验证 status VO 字段集合精确、demoMode 两种分支。
- `ModelConfigStatusControllerTest`（WebMvcTest + @WithMockUser）：验证 USER 200、ADMIN 端点 403、字段无 URL/掩码。
- G4：全量 `mvn test` + `mvn package` + `npm run build` + lint `--dupes`。

## 5. 审批记录

- gate: G1/G2/G3（L1 合并一页）
- by: 用户
- channel: 会话 AskUserQuestion（选项「修复配置 API 403」）
- at: 2026-12-09
- quote: 「修复配置 API 403」
- scope: 仅本 change 的非目标与验收范围
