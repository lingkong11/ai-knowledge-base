# 证据汇总 — KB-FIX-001

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-FIX-001
- 分支：feat/KB-FIX-001-deepseek-provider → dev
- 范围：modelgateway 的 LlmPortFactory + 测试 + .env.example
- G4 tree：238881cb41b84f9ab143142c030241251e49c203
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Windows；本地仓库 E:\repo
- 复用来源：KB-AI-001 的 `openAiPort()` OpenAI 兼容链路

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | `LLM_PROVIDER=deepseek` 启动报错 | `createBasePort()` 注册 `case "deepseek"`，复用 `openAiCompatiblePort` 走标准 ChatClient |
| 2 | 默认 baseUrl | deepseek 留空 URL 时默认 `https://api.deepseek.com/v1` |
| 3 | URL 误填兜底 | `normalizeBaseUrl` 剥离 `/chat/completions` 后缀与尾斜杠，避免 SDK 二次拼接 |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 失败复现 | `mvn -q -o -Dtest=LlmPortFactoryTest test`（T1 时） | e95aef0 | exit 1，`不支持的 LLM_PROVIDER: deepseek`，与用户报错逐字一致 |
| 全量测试 | `mvn -q -o test`（feat 分支 + dev 合并后各一次） | 238881cb41b84f9ab143142c030241251e49c203 | exit 0，40 测试 / 0 失败 / 0 错误 / 0 跳过 |
| 覆盖率 | 本 change 新增 5 个断言覆盖 deepseek 路由 / 默认 baseUrl / 后缀剥离 / 缺 key；JaCoCo 行覆盖门禁沿用 KB-AI-001 未接入状态 | 238881cb41b84f9ab143142c030241251e49c203 | 断言全绿；行覆盖率 ≥90% 待 JaCoCo 接入统一度量 |
| 定向测试 | `mvn -q -o -Dtest=LlmPortFactoryTest test` | f8846c1 | exit 0，deepseek 类型/默认 URL/后缀剥离/缺 key 均绿 |
| 启动验证 | `LLM_PROVIDER=deepseek LLM_API_KEY=sk-test-not-real-for-startup mvn -q -o -Dtest=ApplicationContextStartupTest test` | f8846c1 | exit 0，Spring 上下文以 deepseek 配置正常启动，原报错消失 |
| 构建 | `mvn -q -o -DskipTests package` | f8846c1 | exit 0 |
| Lint | `dev_loop_lint.py --root . --staged --dupes` | 238881cb41b84f9ab143142c030241251e49c203 | 0 block |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
构建命令 : MAVEN_OPTS="-Dmaven.wagon.http.ssl.insecure=true -Dmaven.wagon.http.ssl.allowall=true" mvn -f server/pom.xml -q -DskipTests package
构建时间 : 2026-12-10
签名     : 无（本地开发包）
```

## 4. 未覆盖与风险

- 真实 DeepSeek 端到端调用未做（需有效 key + 出网）；本 change 验证的是"工厂能构建出标准 ChatClient 适配器 + 上下文正常启动"，未验证远端 HTTP 200。
- 用户 `.env` 里 `LLM_MODEL=deepseek-flash` 不是 DeepSeek 官方模型名（官方为 `deepseek-chat` / `deepseek-reasoner`），启动已不报错，但实际调用可能 400；需用户确认模型名后自行调整。此项不在本 change 代码范围内。
- G5 发布需用户明确确认；未 push、未打 tag、未发布。

## 5. 提交

- T1 `e95aef0` `test(KB-FIX-001): T1 deepseek provider 失败测试复现启动报错`
- T2 `f8846c1` `fix(KB-FIX-001): T2 注册 deepseek provider 并归一化 OpenAI 兼容 baseUrl`
- 合并 `55ad55c`（tree `238881cb41b84f9ab143142c030241251e49c203`）

## 6. 回滚

- 保留分支：feat/KB-FIX-001-deepseek-provider
- 回滚命令：`git revert -m 1 55ad55c`
