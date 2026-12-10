# KB-AI-012 契约

## 1. 领域端口（JDK-only）

```java
record StoredPromptSpec(String code, String role, String task, String contextLabel, String format)
interface PromptSpecStore {
    Optional<StoredPromptSpec> findByCode(String code);
    List<StoredPromptSpec> all();
    Optional<String> selectedCode(String tenantId);
    void select(String tenantId, String code);
}
```

## 2. HTTP

| 端点 | 请求 | 成功 | 失败 |
|---|---|---|---|
| `GET /api/prompt-specs` | 无 | 200 `{"specs":[{"code","role","task","contextLabel","format","description"}]}` | — |
| `PUT /api/prompt-specs/current` | `{"code":"SUPPORT_AGENT"}` | 200 `{"code":"SUPPORT_AGENT"}` | 400 未知 code；403 非 ADMIN |

## 3. 预设

- `KB_ASSISTANT`：默认，等价于 `PromptSpec.knowledgeBase()`。
- `SUPPORT_AGENT`：客服话术助手。
- `TECH_WRITER`：技术文档助手。

## 4. 数据库

```sql
CREATE TABLE prompt_spec (
  code TEXT PRIMARY KEY,
  role TEXT NOT NULL,
  task TEXT NOT NULL,
  context_label TEXT NOT NULL,
  format TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE kb_tenant (
  id TEXT PRIMARY KEY,
  prompt_spec_code TEXT NOT NULL DEFAULT 'KB_ASSISTANT',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
```

## 5. 兼容

- `PromptRenderer()` 与 `PromptRenderer.render(question, context)` 保持原行为。
- `RagQueryUseCase` 旧 3 参构造器保留，内部使用默认 resolver。
