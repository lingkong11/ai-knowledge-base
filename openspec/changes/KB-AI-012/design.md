# KB-AI-012 方案

## 选型

- **存储**：`prompt_spec(code TEXT PK, role TEXT, task TEXT, context_label TEXT, format TEXT, description TEXT, updated_at)`；`kb_tenant(id TEXT PK, prompt_spec_code TEXT NOT NULL DEFAULT 'KB_ASSISTANT')`。
- **端口**：`modelgateway/domain/PromptSpecStore`：`Optional<StoredPromptSpec> findByCode(String code)`、`Optional<String> selectedCode(String tenantId)`；domain JDK-only。
- **解析**：`PromptSpecResolver` 在 modelgateway/application：取租户 code → store 查 spec → 缺失降级 `PromptSpec.knowledgeBase()`；每次调用都查库（无缓存），满足「改库即生效」。
- **渲染**：`PromptRenderer` 新增 `render(PromptSpec spec, String question, String context)`；旧构造器与 `render(question, context)` 保留，内部用默认 spec。
- **管理端点**：`GET /api/prompt-specs` 返回预设列表；`PUT /api/prompt-specs/current` 请求体 `{"code":"..."}`，校验 code 存在后写 `kb_tenant`；用 `AuthPrincipal.role()` 判 ADMIN。

## 3 预设文案

| code | role | task | contextLabel | format |
|---|---|---|---|---|
| KB_ASSISTANT | 现有企业知识库助手 | 制度/流程/报销 | 检索到的制度片段 | 现有格式 |
| SUPPORT_AGENT | 客服话术助手，面向员工咨询 | 用亲切口吻解答员工日常咨询 | 知识库参考话术 | 分点作答，结尾给出下一步 |
| TECH_WRITER | 技术文档助手，面向开发与运维 | 基于技术文档给出操作步骤与风险提示 | 检索到的技术文档 | 步骤编号，标注前提与风险 |

## 模块边界

```
modelgateway/domain     StoredPromptSpec(record), PromptSpecStore(port)
modelgateway/application PromptSpecResolver
modelgateway/infrastructure JdbcPromptSpecStore, PromptGatewayConfig
modelgateway/interfaces PromptSpecController, PromptSpecDtos
conversation/application RagQueryUseCase 构造器扩展
```

## 状态与错误

| 场景 | 处理 |
|---|---|
| 租户未配置 code | 使用 KB_ASSISTANT |
| code 未知 / spec 缺失 | 降级默认，不抛异常 |
| 非 ADMIN 写配置 | 403 |
| code 不存在 | 400 |

## 测试策略

- 端口单测：假 store 覆盖命中/降级/空文案。
- JDBC 单测：H2 建表与 3 预设种子，更新 role 后下一次读取即新值。
- 渲染测试：`PromptSpecResolver` 输出注入 `PromptRenderer.render`，断言 system 段含目标 role。
- 端点测试：MockMvc 断言 GET 列表、PUT 成功/403/400。

## 风险与回滚

- 风险：知识库租户表新增会与现有 `kb_user.tenant_id` 无 FK 约束；用 upsert 兜底默认租户。
- 风险：每次渲染查库带来一次 JDBC 往返；本 demo 规模可接受，后续可加短 TTL 缓存（另卡）。
- 回滚：`git revert -m 1 <merge>`；保留 `feat/KB-AI-012`。
