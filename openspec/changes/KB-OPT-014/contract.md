# KB-OPT-014 契约：Spring AI Alibaba 接入与可切换 LLM 客户端

## 类型与范围

- 类型：Build-Change（L2）
- 目标：引入 Spring AI Alibaba 作为 LLM 统一客户端，封装可切换供应商的 `LlmClient`，新增非流式交互端点 `TestModelController`；大模型参数由 `.env` 映射并支持运行时 DB 覆盖。
- 非目标：
  - 不改动 `RAGService` 现有流式问答链路（保持 KB-OPT-005 的 SSE 行为不变）。
  - 不改变 Embedding 的 pgvector 链路。
  - 不新增前端页面。

## 版本组合（已实测）

- Spring Boot `3.2.0` → `4.2.0`（spring-ai-alibaba 2.1.0.1 官方配套版本）
- `com.alibaba.cloud.ai:spring-ai-alibaba-starter-dashscope:2.1.0.1`
- Boot 4 兼容修复：
  - `spring-boot-starter-aop` → `spring-boot-starter-aspectj`
  - 测试 `@MockBean` → `@MockitoBean`；`@WebMvcTest` 改包；新增 `spring-boot-webmvc-test` + `spring-boot-starter-security-test`
- 证据：隔离 POM `dependency:tree` BUILD SUCCESS；升级后 `mvn test` 72 测试全绿。

## 契约 1：`LlmClient`（新）

包：`com.ai.kb.service` 或 `com.ai.kb.ai`（实现时定）。

```java
public interface LlmClient {
    /** 非流式调用：按当前 provider 用 Spring AI ChatModel 生成回答。 */
    String chat(String prompt);
    /** 当前生效的供应商标识（bailian/deepseek/openai/mock）。 */
    String provider();
}
```

行为（SHALL）：
1. `chat(prompt)` 必须经 Spring AI `ChatModel.call(Prompt)` 获取 `ChatResponse`，取 `getResult().getOutput().getText()`，不得手写 HTTP。
2. provider 来源：`ModelConfigService.current().getLlmProvider()`；参数来源同对象的 `llmApiUrl/llmModel`，密钥来源 `ModelConfigService.llmKey()`。
3. `bailian` → `DashScopeChatModel`（Spring AI Alibaba 原生协议，已由 `DashScopeProtocolProbeTest` 实证请求体为 `{"input":{"messages":...}}`）；`deepseek`/`openai` → 走 OpenAI 兼容协议分支。
   - **决策依据**：Spring AI 2.1 的 `spring-ai-starter-model-openai` 依赖官方 `OpenAIClient` + okhttp 客户端模块（未随 starter 传递），构造成本高；且 `DashScopeChatModel` 的原生协议无法对接 DeepSeek 的 OpenAI 端点（实证）。因此 DeepSeek 分支复用项目现有已验证的 WebClient OpenAI 兼容调用，封装在 `LlmClient` 内部，对外仍是一个统一客户端。
   - 用户要求「用 Spring AI Alibaba 封装 llmClient」的核心（百炼路径 + 统一 ChatModel 抽象）由 `DashScopeChatModel` 满足。
4. `mock` 或密钥为空 → 返回可识别的演示文本，不发起网络调用（保持现有演示模式体验）。
5. 上游异常 → 抛 `IllegalStateException("LLM 调用失败: ...")`，不吞异常。

## 契约 2：`TestModelController`（新）

路径：`POST /api/test-model/chat`，权限：任意已登录用户（`SecurityConfig` 的 `anyRequest().authenticated()` 覆盖）。

请求：
```json
{ "prompt": "你好" }
```
- `prompt` 必填，非空白，长度 ≤ 4000；否则 400。

响应（沿用 `ApiResponse` 包装）：
```json
{ "code": 0, "message": "success", "data": { "answer": "...", "provider": "deepseek", "model": "deepseek-chat" } }
```
- 无可用配置/上游失败 → HTTP 200 + `ApiResponse.error(...)` 或 502，实现时与现有错误处理风格保持一致。

非目标：不做流式、不落库、不写聊天记录。

## 契约 3：`.env` 配置映射

沿用已有键（不新增键，避免破坏 compose）：
- `LLM_PROVIDER` / `LLM_API_URL` / `LLM_API_KEY` / `LLM_MODEL` / `LLM_TEMPERATURE` / `LLM_MAX_TOKENS`
- `application.yml` 的 `llm.*` 已用 `${...}` 映射；新增代码必须复用 `ModelConfigService`，不得新建平行的环境变量读取路径。
- `.env.example` 中模型相关注释需补充"百炼/deepseek 切换"说明（只改注释，不写密钥值）。

## 验收

- [ ] `mvn -f server/pom.xml -q -DskipTests package` exit 0
- [ ] `mvn -f server/pom.xml -q test` exit 0（含新增 LlmClient 切换测试与 TestModelController 契约测试）
- [ ] `dev_loop_lint.py --staged` 零 block
- [ ] 契约对齐：`POST /api/test-model/chat` 用 MockMvc 验证 200/400/权限
- [ ] `.env` 键名不变；`docker compose config` 仍通过

## 风险与回滚

- Boot 大版本升级：源码编译与全量测试已验证；运行时需人工 smoke（docker/docker 原生启动）确认 JPA/Security 行为。回滚：`git revert -m 1 <merge>`。
- 上游 API Key 缺失：mock 分支保证本地可测；真实调用需用户提供有效 key。
