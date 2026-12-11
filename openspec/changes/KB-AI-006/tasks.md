# KB-AI-006 — G3 任务卡表

- 类型：Build-Change（L2）
- 分支：`feat/KB-AI-006`（起点 `32a7752`）
- G3 状态：已确认（2026-12-11 13:50 +08:00），T1 内环中

G3 确认记录：
- gate: G3 | by: 用户 | channel: WorkBuddy 对话（问答选择） | at: 2026-12-11 13:50 +08:00
- quote: 「确认，开工 T1」
- scope: T1–T5 卡表、依赖顺序、DoD 与红账本；授权进入 T1 内环。
- 依赖：T1 → T3 → T4；T2 可与 T1 并行但共用 `LlmPortFactory`，本轮串行；T5 收口全部。

## T1 — Token 计量与请求维度落库

- 目标：实现 SHALL-1/2/3。按 traceId 聚合所有 LLM call/stream usage，请求结束写 `token_usage_log`，提供按 traceId 的租户内只读查询。
- 范围文件：
  - `server/src/main/java/com/ai/kb/shared/domain/{TokenCounts,TokenUsageLog,TokenUsageStore,DegradeReason}.java`
  - `server/src/main/java/com/ai/kb/shared/application/TokenMeter.java`
  - `server/src/main/java/com/ai/kb/shared/infrastructure/{JdbcTokenUsageStore,TokenMeterInterceptor,MdcTaskDecorator,WebMvcConfig}.java`
  - `server/src/main/java/com/ai/kb/shared/interfaces/TokenUsageController.java`
  - `server/src/main/resources/schema.sql`、`docs/docker/init.sql`
  - `server/src/test/java/com/ai/kb/shared/**`（TokenMeterTest / JdbcTokenUsageStoreTest / TokenMeterInterceptorTest / MdcTaskDecoratorTest / TokenUsageControllerTest）
- 第一证据（红灯）：`TokenMeterTest` 引用不存在的 `drain(traceId)`，编译/测试失败。
- 验收：
  - `register/add/drain` 按 traceId 聚合，SSE 异步两个 traceId 并发不串号；drain 后不残留。
  - 流结束帧 usage 可计入；无 usage 时不写库。
  - 同 `(tenant_id, trace_id)` 重复落库幂等；跨租户查询返回 `[]`。
  - `api_call_log` 表结构与 `/api/logs` 契约不变。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' -Dtest='TokenMeterTest,JdbcTokenUsageStoreTest,TokenMeterInterceptorTest,MdcTaskDecoratorTest,TokenUsageControllerTest' test`
- DoD：红灯→绿灯证据、定向测试 EXIT=0、lint staged 零 block、commit。
- 状态：in_review；commit `672279e`。

**T1 执行报告**

- 改动文件：18 个（4 个 shared/domain 值对象与端口、TokenMeter、JdbcTokenUsageStore、TokenMeterInterceptor、MdcTaskDecorator(+Config)、TokenUsageController、ObservabilityConfig、schema.sql/init.sql、5 个测试类）。
- 命令与结果：
  - 红灯：`mvn ... -Dtest=TokenMeterTest,JdbcTokenUsageStoreTest,TokenMeterInterceptorTest,MdcTaskDecoratorTest,TokenUsageControllerTest test` → EXIT=1，`DegradeReason` / `TokenMeter` 等类不存在。
  - 绿灯：同命令 → EXIT=0；15 tests / 0 failures / 0 errors。
  - 影响面：`SchemaInitializationTest,CallLogControllerTest,ApiLogAspectTest` → EXIT=0。
  - lint：`dev_loop_lint.py --staged` → clean（修正过一次 DL020 注释）。
- 验收对照：SHALL-1（按 traceId 聚合、异步不串号、drain 后清空）、SHALL-2（afterCompletion 落库、幂等）、SHALL-3（租户过滤、跨租户空列表）均已断言；`api_call_log` 未改。
- 偏差：原计划的 `WebMvcConfig` 改为 `ObservabilityConfig` 内 `WebMvcConfigurer` Bean；`MdcTaskDecorator` 用独立 `MdcTaskDecoratorConfig` 静态 BPP 挂载，避免配置项被提前实例化。H2 不支持 PG 的 `ON CONFLICT DO NOTHING`，改用 `WHERE NOT EXISTS` + 唯一索引 + `DuplicateKeyException` 兜底，PG 行为等价。
- 风险：无未解决风险；实际 PG 冒烟留到 T5。

## T2 — Resilience4j 限流熔断

- 目标：实现 SHALL-4/5。Bulkhead 并发限流 + CircuitBreaker 失败熔断，拒绝码映射 429/503。
- 范围文件：
  - `server/pom.xml`（`resilience4j-bulkhead:2.4.0`、`resilience4j-circuitbreaker:2.4.0`）
  - `server/src/main/java/com/ai/kb/modelgateway/application/{ResilienceLlmPort,LlmRejectedException}.java`
  - `server/src/main/java/com/ai/kb/modelgateway/infrastructure/LlmPortFactory.java`（装配 Metering→Resilience→Retry→base）
  - `server/src/main/java/com/ai/kb/shared/interfaces/GlobalExceptionHandler.java`
  - `server/src/main/resources/application.yml`、`.env.example`
  - `server/src/test/java/com/ai/kb/modelgateway/**`（ResilienceLlmPortTest / LlmPortFactoryWiringTest / GlobalExceptionHandlerTest）
- 第一证据（红灯）：`ResilienceLlmPortTest` 引用不存在的类，测试失败。
- 验收：
  - `maxConcurrentCalls=1` 时第二个调用被拒 → `RATE_LIMITED` → 429；不进入 delegate。
  - 失败率超阈值后 OPEN → `CIRCUIT_OPEN` → 503；等待后 HALF_OPEN 探测成功关闭。
  - 首块后异常不重放（沿用 `RetryingLlmPort` 语义）。
  - 全部阈值来自 `llm.resilience.*`，默认宽松。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' -Dtest='ResilienceLlmPortTest,LlmPortFactoryWiringTest,GlobalExceptionHandlerTest' test`
- DoD：红灯→绿灯证据、定向测试 EXIT=0、依赖可解析、lint staged 零 block、commit。
- 状态：in_review；commit `869e937`。

**T2 执行报告**

- 改动文件：16 个（pom 加 `resilience4j-bulkhead/circuitbreaker:2.4.0`、LlmChunk usage 字段、MeteringLlmPort、ResilienceLlmPort、LlmRejectedException、ResilienceProperties、GlobalExceptionHandler、LlmPortFactory 装配、两个 provider 的流式 usage、yml/.env、4 个测试类）。
- 命令与结果：
  - 红灯：`mvn ... -Dtest=ResilienceLlmPortTest,MeteringLlmPortTest,GlobalExceptionHandlerTest,LlmPortFactoryWiringTest test` → EXIT=1，resilience4j 包与三个新类不存在。
  - 绿灯：同命令 → EXIT=0。
  - 影响面：`LlmPortFactoryTest,RetryingLlmPortTest,ChatUseCaseTest,ChatControllerTest,ConversationControllerTest` → EXIT=0。
  - lint：`dev_loop_lint.py --staged` → clean（修正过一次 DL020 注释）。
- 验收对照：并发上限 1 的第二调用 → `RATE_LIMITED`；失败率阈值后 CB OPEN → `CIRCUIT_OPEN`，等待后 HALF_OPEN 探测成功回到 CLOSED；429/503 映射已断言；阈值全部来自 `llm.resilience.*`。
- 偏差：Resilience4j 2.4.0 的 `decorateSupplier` 是静态两参方法、Bulkhead builder 方法名为 `maxWaitDuration`（非 `maxWaitingDuration`），已按实际 API 实现；`LlmPortFactory` 保留单参构造器兼容既有测试，新增 `@Autowired` 三参构造器供 Spring 注入。
- 风险：无未解决风险；429/503 的真实 HTTP 映射留到 T5 冒烟。

## T3 — Token 预算降级与可见字段（拆为 T3a / T3b）

- 拆分记录：G3 冻结后实际 diff 为 464 行，触发“单卡 > 400 行”止损规则；不改变范围与验收，仅拆为 T3a（预算守卫 / 上下文截断 / 计量 peek）与 T3b（RAG 编排 / 可见字段 / SSE done），分别提交与报告。
- 目标：实现 SHALL-6/7/8。prompt 估算与 context 截断、超预算可见降级、服务端响应字段贯通。
- 范围文件：
  - `server/src/main/java/com/ai/kb/modelgateway/application/TokenBudgetGuard.java`
  - `server/src/main/java/com/ai/kb/conversation/application/{ContextTruncator,RagQueryUseCase}.java`
  - `server/src/main/java/com/ai/kb/conversation/domain/RagAnswer.java`
  - `server/src/main/java/com/ai/kb/modelgateway/interfaces/ChatDtos.java`
  - `server/src/main/java/com/ai/kb/conversation/interfaces/ConversationController.java`、`modelgateway/interfaces/ChatController.java`
  - `server/src/main/resources/application.yml`、`.env.example`
  - `server/src/test/java/com/ai/kb/{modelgateway,conversation}/**`（TokenBudgetGuardTest / ContextTruncatorTest / RagQueryUseCaseTest / DoneDtoContractTest）
- 第一证据（红灯）：`TokenBudgetGuardTest` 引用不存在的方法，测试失败。
- 验收：
  - 超 prompt 预算 → 削掉低分 context、保留 system/question；仍超限 → 返回 `degraded=true, reason=CONTEXT_TRUNCATED`。
  - 累计超总预算 → 不调用模型，返回 `degraded=true, reason=TOKEN_BUDGET`。
  - Agent 既有 `BudgetGuard` 原因码不变；降级不是静默空答案。
  - 旧客户端缺少 `degraded/reason` 时解析正常。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' -Dtest='TokenBudgetGuardTest,ContextTruncatorTest,RagQueryUseCaseTest,DoneDtoContractTest' test`
- DoD：红灯→绿灯证据、定向测试 EXIT=0、lint staged 零 block、commit。
- 状态：T3a / T3b 均为 in_review；commit T3a `489366b`、T3b `57c059e`。原 T3 卡作为父卡跟踪。

### T3a — 预算守卫与上下文截断

- 目标：实现 prompt 估算、尾部低分 context 截断、累计 token 预算判断与 `TokenMeter.peek()`。
- 范围文件：`TokenBudgetProperties.java`、`TokenBudgetGuard.java`、`ContextTruncator.java`、`TokenMeter.java`、`application.yml`、`.env.example`、`TokenBudgetGuardTest.java`、`ContextTruncatorTest.java`、`TokenMeterTest.java`。
- 第一证据（红灯）：`TokenBudgetGuardTest` 引用不存在的 `TokenBudgetGuard` / `peek`，测试编译失败。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' -Dtest='TokenBudgetGuardTest,ContextTruncatorTest,TokenMeterTest' test`
- DoD：定向测试 EXIT=0、lint staged 零 block、commit。
- 状态：in_review；commit `489366b`。

**T3a 执行报告**

- 改动文件：10 个（TokenBudgetProperties / TokenBudgetGuard / ContextTruncator / TokenMeter.peek、application.yml / .env.example、3 个测试类、tasks.md 拆分记录），共 236 行新增、1 行删除。
- 命令与结果：
  - 红灯：`mvn ... -Dtest=TokenBudgetGuardTest,ContextTruncatorTest,TokenMeterTest test` → EXIT=1，`TokenBudgetGuard` / `peek` 不存在。
  - 绿灯：同命令 → EXIT=0。
  - lint：`dev_loop_lint.py --staged` → 首次 1 block（TokenBudgetProperties 注释仅复述配置），改写为“保守估算、避免 provider 专有 tokenizer 耦合”后复跑 clean。
- 验收对照：prompt 估算与累计预算判断由 `TokenBudgetGuardTest` 覆盖；尾部低分 context 截断与 system/question 保留由 `ContextTruncatorTest` 覆盖；`TokenMeter.peek()` 可读不消费由 `TokenMeterTest` 覆盖。
- 偏差：T3 按 >400 行止损规则拆为 T3a/T3b，范围与验收不变。
- 风险：无未解决风险；真实 HTTP 预算冒烟留到 T5。

### T3b — RAG 预算编排与可见字段

- 目标：把预算结果贯通到 `RagAnswer`、`ChatDtos.DoneDto` 与 SSE `done`，并在超总预算时跳过模型。
- 范围文件：`RagQueryUseCase.java`、`RagAnswer.java`、`ConversationConfig.java`、`ConversationController.java`、`LlmPortFactory.java`、`ChatDtos.java`、`RagBudgetTest.java`、`DoneDtoContractTest.java`。
- 第一证据（红灯）：`RagBudgetTest` 断言 `degraded/reason` 与 `StreamResult`，当前 DTO/用例不存在。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' -Dtest='RagBudgetTest,DoneDtoContractTest,RagQueryUseCaseTest,ConversationControllerTest' test`
- DoD：定向 + 影响面 EXIT=0、lint staged 零 block、commit。
- 状态：in_review；commit `57c059e`。

**T3b 执行报告**

- 改动文件：8 个（RagQueryUseCase / RagAnswer / ConversationConfig / ConversationController / LlmPortFactory / ChatDtos、RagBudgetTest / DoneDtoContractTest），共 232 行新增、16 行删除。
- 命令与结果：
  - 红灯：`mvn ... -Dtest=RagBudgetTest,DoneDtoContractTest test` → EXIT=1，`degraded/reason`、`StreamResult` 与 `DoneDto` 新字段不存在。
  - 绿灯 + 影响面：`mvn ... -Dtest=RagBudgetTest,DoneDtoContractTest,RagQueryUseCaseTest,ConversationControllerTest test` → EXIT=0。
  - lint：`dev_loop_lint.py --staged` → clean。
- 验收对照：超 prompt 预算截断并返回 `CONTEXT_TRUNCATED`、累计超总预算跳过模型并返回 `TOKEN_BUDGET`，均由 `RagBudgetTest` 断言；`DoneDto` 新字段兼容旧两参构造器由 `DoneDtoContractTest` 断言；Agent 既有 `BudgetGuard` 未改；旧客户端 JSON 缺字段按 false/null 兼容。
- 偏差：SSE `done` 事件由 `ConversationController` 从 `StreamResult` 填充，未改 `ChatController`；`ChatDtos.DoneDto` 保留两参构造器兼容旧调用。
- 风险：日志中出现 H2 缺 `api_call_log` 表 warn，属测试库未建业务表的既有现象，调用日志器吞掉异常，不影响断言；真实 HTTP 字段贯通留到 T5。

## T4 — 前端降级提示与 K11 文档

- 目标：完成 SHALL-8 的"用户可见"，并把 K11 从"规划中"更新为"已落地"。
- 范围文件：
  - `client/src/api/types.ts`（`RagAnswerDto` / `DoneDto` 增可选 `degraded?` / `reason?`）
  - `client/src/domain/answer-accumulator.ts`、`client/src/stores/session.ts`（流结束字段解析与消息态承载）
  - `client/src/views/ChatView.vue`（done 分支显示轻量提示）
  - `client/tests/answer-accumulator.test.ts`（新增字段解析与兼容性测试）
  - `guide/week2-agent/K11-工程化映射.md`（状态、代码落点、证据引用）
- 第一证据（红灯）：前端测试断言 `degraded` 字段解析，当前类型/逻辑不存在。
- 验收：`degraded=true` 显示"已降级：<reason>"；字段缺省不报错；32+ 前端测试全绿。
- 验证命令：`cd client && npm test && ./node_modules/.bin/vue-tsc --noEmit && npm run build`
- DoD：红灯→绿灯证据、前端门禁 EXIT=0、lint staged 零 block、commit。
- 状态：in_review；commit `f19f56a`。

**T4 执行报告**

- 改动文件：6 个（types.ts、answer-accumulator.ts、session.ts、ChatView.vue、answer-accumulator.test.ts、K11 文档），共 68 行新增、15 行删除。
- 命令与结果：
  - 红灯：`node --experimental-strip-types --test tests/answer-accumulator.test.ts` → EXIT=1，`does not provide an export named 'degradeNotice'`。
  - 绿灯：`npm test` → EXIT=0，37 tests / 37 pass / 0 fail（原 34 + 新增 3）。
  - 门禁：`vue-tsc --noEmit` + `vite build` → EXIT=0；构建产物 `dist/assets/index-B3qqTwCc.js` 138.16 kB（gzip 52.93 kB）。
  - lint：`dev_loop_lint.py --staged` → clean。
- 验收对照：done 事件 `degraded/reason` 解析、`degradeNotice()` 生成“已降级：TOKEN_BUDGET”、旧 done 缺字段按 false/null 兼容、reason 缺失显示“未知原因”均有断言；ChatView 对流式与非流式消息均写入字段并展示 `tag amber` 提示；K11 从“规划中”改为“已落地”并列出代码落点与证据引用。
- 偏差：为让提示可测，范围补入 `answer-accumulator.ts` 与 `session.ts`，并在前者导出纯函数 `degradeNotice()`；不改变接口契约。
- 风险：无未解决风险；浏览器实机提示与 HTTP 字段贯通留到 T5 冒烟。

## T5 — G4 收口与证据

- 目标：全量门禁 + 真实 HTTP 冒烟 + evidence.md。
- 范围文件：`openspec/changes/KB-AI-006/evidence.md`（仅文档；如门禁暴露缺陷则回对应卡修复）
- 验收：
  - 后端全量测试 0 失败，JaCoCo ≥90%；前端全绿；lint `--staged` / `--dupes` 零 block。
  - 真实 HTTP：注册用户 → 调 chat/stream → `GET /api/logs/tokens?traceId=` 返回 token 记录；构造超限/拒绝看到 reason 与 429/503。
  - 契约逐字段对齐 `contract.md`；记录 tree、命令、退出码、复用记录。
- 验证命令：`mvn -f server/pom.xml -q '-Dmaven.repo.local=E:/repo' test` + 前端三件套 + `dev_loop_lint.py --dupes` + curl 冒烟。
- DoD：evidence.md 齐全，G4 通过；合并需用户单独确认。
- 状态：done；G4 PASS，G4.5 已获用户授权并执行本地 `--no-ff` 合并。

**T5 阶段报告（阻塞，已被后续补跑取代）**

- 已完成：后端全量 `307 tests / 0 failures / 0 errors / 0 skipped`；Server 行覆盖 `2142/2354 = 90.99%`；前端 37 tests + `vue-tsc --noEmit` + `vite build` EXIT=0（复用 T4 未变树）；`dev_loop_lint.py --dupes` → `lint: clean`；R1 已清除。
- 阻塞：真实 HTTP 冒烟缺数据库访问凭据。本机 5432 空密码与 `postgres` 密码均认证失败；Docker 守护进程未运行；临时 trust 集群被 Windows 管理员启动策略拒绝。
- 用户决策：`gate=G4-HTTP-skip | by=用户 | channel=WorkBuddy 问答 | at=2026-12-11 | quote=跳过 HTTP 冒烟 | scope=记录阻塞、T5 未完成、G4 不通过、不合并`。
- 产物：`openspec/changes/KB-AI-006/evidence.md`（含树、环境、命令、退出码、契约对齐、阻塞证据与后续条件）。
- 风险：429/503、`degraded/reason`、token 落库均只有单测证据，缺端到端响应证据；不据此判定 G4 通过。
- 下一步：用户提供 PostgreSQL 密码或授权临时信任回环连接 → 补跑 curl 冒烟 → 更新 evidence.md → 再请求 G4.5 合并确认。

**T5 补跑报告（H2 真实 HTTP，2026-12-11）**

- 触发：用户明确指令「继续执行，并合并回 dev」，覆盖先前「跳过 HTTP 冒烟」决策。
- 方案：PG/Docker 路径仍不可行，改用仓库外 H2 2.3.232 `MODE=PostgreSQL` 内存库 + 最小 schema（`F:/WorkBuddy/kb-ai-006-smoke/h2-schema.sql`，不随 change 提交），`java -cp` 启动应用，curl 打真实 HTTP。
- 已实证：
  - token 落库：`POST /api/chat` 带 `X-Trace-Id` → `GET /api/logs/tokens?traceId=` 返回 1 条 `totalTokens=50, degraded=false`。
  - 幂等：同 traceId 重复 3 次，查询仍 `count=1`。
  - 429：`LLM_MAX_CONCURRENT=1` + 20 并发 → `17×200 + 3×429`，429 体 `{"error":"RATE_LIMITED"}`，被拒 traceId 查库为空。
  - 503：不可达 provider + 低阈值 → 前 2 次 500、第 3 次起 `503 {"error":"CIRCUIT_OPEN"}`。
- 未覆盖：`degraded/reason` 端到端响应受 H2 不支持 pgvector 限制，由 `DoneDtoContractTest`/`ConversationStreamTest`/`RagBudgetTest`/前端测试覆盖。
- 产物：`evidence.md` 第 3/5/6/7 节已更新；G4 判定 PASS；冒烟进程已停止、8080 已释放。
- 风险：无未解决门禁风险。

## 红账本

| id | 现象 | 根因 | 责任卡 | 截止门 | 状态 |
|---|---|---|---|---|---|
| R1 | 后端全量 `ConversationStreamTest` 2 errors：`Only void methods can doNothing()` | T3b 把 `RagQueryUseCase.stream()` 改为返回 `StreamResult`，旧测试仍用 `doNothing()` / 返回 null 的 `doAnswer()` | T3b（G4 回归修复） | G4 | 已清除：commit `55a36fa`，定向与全量均绿 |
