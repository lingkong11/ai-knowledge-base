# KB-AI-014 — 设计

## 归类原则（行为不变）

| 字符串类别 | 目标形态 | 例子 |
|---|---|---|
| 有限状态 / 角色 / provider / 节点 | 枚举（domain 层，JDK-only） | 审批动作、文档状态、provider 名、checkpoint provider、CallNode |
| 跨模块固定业务标识 | 常量类（`shared/domain/Constants` 或各 context 常量） | 工具名 `kb_search`/`leave_apply`、端点路径、prompt 段落标签 |
| 环境相关值 | `@ConfigurationProperties` / `@Value` | provider base url、模型名、预算阈值 |

**排除**：SLF4J 日志模板、SQL 片段、JSON 字段名、测试夹具数据、数据库已有行的字符串值。

## 分层

- 枚举放对应 context 的 `domain`（JDK-only），如 `identity/domain/TenantRole` 已有；
  本次新增的 provider/节点枚举放各自 domain 或复用 `shared/domain/CallNode`。
- 常量放 `shared/domain/BusinessConstants`（JDK-only），业务代码引用常量而非裸字面量。
- 配置化值沿用既有 `LlmProperties` / `AgentBudget` / `EmbeddingProperties`，
  不新建配置体系。

## 表征测试（SHALL-3）

重构前先固化行为快照：
- `PromptRenderer.render()` 输出逐字节一致；
- HTTP 契约字段值（枚举 `name()`）与既有 DTO 一致；
- SQL 生成结果一致。

手写表征测试使用重构前期望的字面量作为断言，重构后断言不变。

## 防回归脚本

`scripts/check-hardcoded-strings.py`：
- 扫描 `server/src/main/java/**/*.java`，跳过注释、日志模板（含 `{}`）、
  SQL 字符串（含 `SELECT/INSERT/UPDATE/DELETE`）、测试目录。
- 白名单：既有已接受字面量（枚举 `name()` 定义处、注解值、配置 key）。
- 对白名单外的业务语义字面量（长度 ≥ 2 且命中状态/工具名/provider 词表）报错退出 1。
- 现有代码扫描退出 0；新增裸字面量被拦。
