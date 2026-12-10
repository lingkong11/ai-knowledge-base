# KB-AI-014 — 契约

## 新增枚举（domain 层，JDK-only）

```java
// agent/domain/ApprovalAction.java
public enum ApprovalAction { APPROVE, REJECT }

// knowledge/domain/VectorProvider.java（或复用既有 provider 判定处）
public enum ProviderKind { MOCK, DASHSCOPE, OPENAI, DEEPSEEK }

// agent/domain/CheckpointProviderKind.java
public enum CheckpointProviderKind { POSTGRES, MEMORY }
```

`shared/domain/CallNode`（KB-AI-013 已建）：HTTP / RETRIEVAL / LLM / TOOL，复用不重建。

## 新增常量

```java
// shared/domain/BusinessConstants.java
public final class BusinessConstants {
    public static final String TOOL_KB_SEARCH = "kb_search";
    public static final String TOOL_LEAVE_APPLY = "leave_apply";
    public static final String PATH_API_PREFIX = "/api";
    public static final String PROMPT_ROLE = "角色";
    public static final String PROMPT_TASK = "任务";
    public static final String PROMPT_FORMAT = "格式";
    public static final String PROMPT_CONTEXT = "上下文";
    public static final String PROMPT_QUESTION = "用户问题";
    // ... 按实际重复出现项补充
}
```

## 契约不变性

- HTTP 请求/响应 JSON 字段值不变（枚举序列化为 `name()`，与既有字符串一致）。
- `docs/docker/init.sql` 既有行的字符串值不变。
- `PromptRenderer.render()` 输出与重构前逐字节一致。

## 扫描脚本契约

```bash
python scripts/check-hardcoded-strings.py
# 退出 0：无新增违规字面量
# 退出 1：发现白名单外业务语义字面量，打印 文件:行号:字面量
```
