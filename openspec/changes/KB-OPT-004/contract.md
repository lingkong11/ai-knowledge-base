# KB-OPT-004 模型配置契约（冻结）

> 状态：frozen（用户 2026-12-09「按推荐来」确认）
> 版本：1.0
> 边界：Server Admin API ↔ Client SettingsView / 管理端

## 1. Provider 类型

| key | 名称 | LLM base URL | Embedding 模型 | 维度 |
|---|---|---|---|---|
| `deepseek` | DeepSeek | `https://api.deepseek.com/v1` | —（不提供 embedding） | — |
| `bailian` | 阿里百炼 | `https://dashscope.aliyuncs.com/compatible-mode/v1` | `text-embedding-v3` | 1024 |
| `openai` | OpenAI | `https://api.openai.com/v1` | `text-embedding-3-small` | 1536 |
| `mock` | 演示模式 | — | — | 1536 |

## 2. 配置 API

```
GET  /api/admin/model-config       → ApiResponse<ModelConfigVO>
PUT  /api/admin/model-config       ← ModelConfigRequest → ApiResponse<Void>
POST /api/admin/model-config/test  ← { provider, type } → ApiResponse<Boolean>
```

`ModelConfigVO`：
```json
{
  "llmProvider": "deepseek",
  "llmApiUrl": "https://api.deepseek.com/v1/chat/completions",
  "llmModel": "deepseek-chat",
  "llmApiKeyMasked": "sk-****3f9a",
  "llmKeyConfigured": true,
  "embeddingProvider": "openai",
  "embeddingApiUrl": "...",
  "embeddingModel": "text-embedding-3-small",
  "embeddingApiKeyMasked": "",
  "embeddingKeyConfigured": false,
  "embeddingDimension": 1536,
  "ragTopK": 5
}
```

`ModelConfigRequest` 同结构，密钥字段为 `llmApiKey` / `embeddingApiKey`；**留空表示不修改**。

## 3. 约束

- 密钥只写不读：GET 仅返回掩码末 4 位与 `keyConfigured`。
- 优先级：管理端配置（DB）> `.env` 环境变量 > `application.yml` 默认值。
- 切换 provider 后无需重启；`ModelConfigService` 维护内存缓存，PUT 时刷新。
- Embedding 维度变化（1536 ↔ 1024）时 VO 带 `dimensionChanged: true`，前端提示重建索引。
- Mock provider 忽略密钥，保证离线可用。

## 4. 验收

- 管理端切换 DeepSeek ↔ 百炼后问答即时生效。
- GET 响应不含完整密钥。
- 维度变化时前端出现重建索引提示。
- 未配置密钥时自动降级 Mock 并在 UI 标识「演示模式」。
