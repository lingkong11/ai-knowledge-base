# K16 DDD 限界上下文与开闭原则（横切，已落地为结构约束）

## 学什么

- 七个限界上下文：`shared` / `identity` / `modelgateway` / `knowledge` / `retrieval` / `conversation` / `agent` / `evaluation`（含 shared 共八个包）。
- 依赖规则（编译期约束）：`interfaces → application → domain ← infrastructure`。
- `domain` 层 **JDK-only**：不 import Spring / 具体 SDK / Jakarta / Jackson。已用 grep 检查三个 domain 目录全部干净。
- 端口（接口）在 domain，适配器在 infrastructure：
  - `LlmPort`、`EmbedPort`、`VectorSearchPort`、`ToolPort`、`CheckpointPort`、`ObjectPort`
- 开闭原则：新增 provider / 新工具 / 新检索策略 = 新增一个适配器 Bean + 配置，不改用例代码。

## 怎么讲

> "我按 DDD 把系统切成几个限界上下文，每个都分 interfaces / application / domain / infrastructure 四层。依赖方向是单向的：接口层调应用层，应用层调领域层，基础设施实现领域端口反向注入。领域层是 JDK-only，不依赖 Spring 和任何 SDK，这保证业务逻辑可独立测试。新增一个模型 provider 只需要实现 LlmPort 并在工厂注册，用例代码一行不改。"

## 代码落点

- 分包：`server/src/main/java/com/ai/kb/{shared,identity,modelgateway,knowledge,retrieval,conversation,agent,evaluation}/`
- 端口示例：`modelgateway/domain/LlmPort.java`、`knowledge/domain/EmbedPort.java`、`retrieval/domain/` 的 SqlAndParams 等。
- 工厂：`modelgateway/infrastructure/LlmPortFactory.java`、`EmbeddingPortFactory.java`。
- 配置装配：`retrieval/infrastructure/RetrievalConfig.java`、`evaluation/infrastructure/EvalConfig.java`。

## 证据

- domain import 检查：`grep -rn 'import org.springframework\|import com.alibaba\|import jakarta\|import com.fasterxml' server/src/main/java/com/ai/kb/{knowledge,retrieval,evaluation}/domain/` → 无输出（clean）。
- `ApplicationContextStartupTest` 全绿，说明 Bean 装配在 mock 模式下无循环依赖。

## 面试要点

- **追问：domain 为什么要 JDK-only？** 答：隔离外部变化；Spring 升级、SDK 换版本不影响业务规则；测试不需要起容器。
- **追问：跨上下文怎么调用？** 答：走应用层用例或 domain 事件，禁止直接引用别的上下文的 entity。例如 `evaluation` 通过 `ProbeResult` 端口对接检索，不直接依赖 retrieval 的 entity。
- **追问：开关原则体现在哪？** 答：`LlmPortFactory.switch(provider)` 加一个 case 就接入新模型；`ToolRegistry` 加一个工具 ReAct 引擎零改动。

## 取舍

四层分包带来更多类和端口接口，换来可替换、可测、边界清晰。小项目会觉得"过度设计"，但这是面试要讲的重点，且实际支撑了 provider 切换和 Mock 降级。
