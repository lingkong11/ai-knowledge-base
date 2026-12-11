# KB-FIX-003 — 卡表

## T1 — 红灯：DashScope 批量上限复现

- [ ] 新增 `server/src/test/java/com/ai/kb/modelgateway/infrastructure/DashScopeEmbedAdapterTest.java`
- [ ] 用可注入的底层 embed 函数模拟 DashScope「单次 >25 抛 The input texts limit 25.」
- [ ] 断言 60 条文本应分 3 批（25/25/10）、结果 60 向量；自定义 batchSize=10 分 10/10/3。
- [ ] 捕获红灯 EXIT=1。

## T2 — 实现分批

- [ ] `DashScopeEmbedAdapter` 增加 batchSize 字段与可注入底层函数（包内可见构造器供测试）。
- [ ] `embed()` 按 batchSize 分批调用，合并结果；空输入直接返回空列表。
- [ ] `EmbeddingProperties` 增加 `Integer batchSize`（默认 25）；`EmbeddingPortFactory` 传入。
- [ ] `application.yml` 增加 `embedding.batch-size: ${EMBEDDING_BATCH_SIZE:25}`。
- [ ] `.env.example` 增加说明。
- [ ] 定向测试转绿，lint staged 零 block，commit。

## T2b — 修复全量红灯：多构造器绑定失败

- [ ] 全量测试暴露 37 errors：`EmbeddingProperties` 两个构造器导致 `@ConfigurationProperties`
      无法推断绑定入口，`No default constructor found`。定向测试漏检。
- [ ] 主构造器加 `@ConstructorBinding`（`org.springframework.boot.context.properties.bind`）。
- [ ] 新增 `EmbeddingPropertiesBindingTest`：`ApplicationContextRunner` 验证 batch-size 等属性绑定与默认值，
      防止多构造器回归。
- [ ] 全量转绿后 commit。

## T3 — G4 收口

- [ ] 后端全量测试 + JaCoCo ≥90.1%；前端门禁；lint dupes。
- [ ] evidence.md 汇总；合并需用户确认。
