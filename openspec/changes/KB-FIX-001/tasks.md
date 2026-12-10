# KB-FIX-001 任务卡

## T1 — 失败测试复现（commit e95aef0）

- 文件：`server/src/test/java/com/ai/kb/modelgateway/infrastructure/LlmPortFactoryTest.java`
- 内容：新增 `deepSeekUsesStandardChatClientAdapter`，断言 deepseek 返回 `SpringAiLlmAdapter`。
- 验证：`mvn -o -Dtest=LlmPortFactoryTest test` → exit 1，
  报错 `java.lang.IllegalStateException: 不支持的 LLM_PROVIDER: deepseek`（LlmPortFactory.java:46），与用户原文一致。
- DoD：红测复现 + lint clean + 独立 commit。

## T2 — 实现 deepseek provider（commit f8846c1）

- 文件：`LlmPortFactory.java` / `LlmPortFactoryTest.java` / `.env.example`
- 内容：
  - switch 增 `case "deepseek" -> deepSeekPort()`；
  - 抽出 `openAiCompatiblePort(provider, defaultBaseUrl)` 供 openai/deepseek 复用；
  - 新增 `normalizeBaseUrl`，剥离用户误填的 `/chat/completions` 与尾斜杠；
  - 补 4 个断言：deepseek 类型、默认 baseUrl、完整路径剥离、deepseek 缺 key 快速失败；
  - `.env.example` 更新 provider 列表与 URL 说明。
- 验证：定向测试 exit 0；`LLM_PROVIDER=deepseek` 启动测试 exit 0；全量 40 测试 exit 0；package exit 0；lint clean。
- DoD：T1 红测转绿 + 无回归 + lint clean + 独立 commit。
