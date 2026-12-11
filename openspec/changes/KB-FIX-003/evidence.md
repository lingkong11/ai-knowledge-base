# KB-FIX-003 — G4 验证记录

- 实现提交：`615669e`（Embedding 按批次解决 25 条上限）
- 修复提交：`9a78577`（显式 ConstructorBinding 修复多构造器配置绑定）
- 规格：`proposal.md` / `tasks.md`（分支 `fix/KB-FIX-003`，从 `dev@c41f239`）
- G4 tree：`128933975e386446653e20b6b4f8d000f39f32ac`
- 日期：2026-12-11
- 状态：G4 通过，待用户确认合并

## 1. 现象与根因

用户上传文档报错 `The input texts limit 25.`。根因：`DashScopeEmbedAdapter.embed()` 把全部切片一次性
`model.embed(texts)` 发给阿里云百炼，DashScope 文本向量 API 单次 input 上限 25 条。此前 smoke 文档
只切出 2 片未触发；真实文档切出 >25 片即报错。

## 2. 红灯 → 绿灯

| 阶段 | 命令 | 结果 |
|---|---|---|
| 红灯 | `mvn -Dtest=DashScopeEmbedAdapterTest test` | EXIT=1；构造器 `DashScopeEmbedAdapter(EmbedFunction,int,int)` 不存在 |
| 绿灯（T2） | 同上（实现分批后） | EXIT=0；7 tests 全绿 |
| 全量红灯 | `mvn test`（T2 后首次全量） | EXIT=1；**37 errors**：`No default constructor found`，全部 Spring context 测试崩溃 |
| 全量绿灯 | 同上（加 `@ConstructorBinding` 后） | EXIT=0；261 tests / 0 failures / 0 errors / 0 skipped |

## 3. 修复要点

- **分批向量化**：`DashScopeEmbedAdapter` 增加 `batchSize`（默认 25）与可注入底层 `EmbedFunction`，
  `embed()` 按 `batchSize` 切片逐批调用、逐批校验维度、合并结果；空输入直接返回空列表。
- **配置绑定**：`EmbeddingProperties` 新增 `Integer batchSize`（默认 25），
  `application.yml` 加 `embedding.batch-size: ${EMBEDDING_BATCH_SIZE:25}`，`.env.example` 同步说明。
- **多构造器修复（全量红灯）**：为兼容旧四参调用保留了两个构造器后，Spring Boot 4.2.0 的
  `@ConfigurationProperties` 无法自动推断绑定构造器，回退找无参构造器失败，导致应用上下文
  加载失败、37 个 context 测试崩溃。给主构造器标注 `@ConstructorBinding` 明确绑定入口后修复。
  新增 `EmbeddingPropertiesBindingTest`（`ApplicationContextRunner`）验证 batch-size 绑定与默认值，
  防止多构造器回归。

## 4. 验证

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 定向测试 | `mvn -Dtest=DashScopeEmbedAdapterTest,EmbeddingPortFactoryTest,IngestUseCaseTest,IngestUseCaseExtraTest test` | 615669e | EXIT=0 |
| 上下文加载 | `mvn -Dtest=ApplicationContextStartupTest,EmbeddingPortFactoryTest,DashScopeEmbedAdapterTest test` | 9a78577 | EXIT=0，应用正常启动 |
| 回归绑定 | `mvn -Dtest=EmbeddingPropertiesBindingTest test` | 9a78577 | EXIT=0，2 tests 全绿 |
| 后端全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 9a78577 | EXIT=0；261 tests / 0 failures / 0 errors / 0 skipped |
| 覆盖率 | 同上（JaCoCo report） | 9a78577 | 行覆盖率 1757/1944 = **90.4%**（达标） |
| 前端 | `npm test` + `vue-tsc --noEmit` + `vite build` | 9a78577 | EXIT=0 |
| 静态门禁 | `dev_loop_lint.py --staged` / `--dupes` | 9a78577 | lint: clean, EXIT=0 |

批次断言：`FakeDashScope` 模拟单次 >25 抛错，60 条文本分 `25/25/10` 三批、结果 60 向量；
自定义 batchSize=10 时 23 条分 `10/10/3`。

## 5. 未覆盖 / 已知现象

- 真实 DashScope 调用未做（无有效模型 key）；分批逻辑用可注入 `EmbedFunction` 与模拟上限验证。
  配置 `EMBEDDING_BATCH_SIZE` 可在环境中覆盖，默认 25 对齐百炼上限。
- 未 push、未打 tag、未部署；合并需用户单独确认。
