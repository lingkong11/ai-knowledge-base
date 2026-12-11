# KB-FIX-002 — 卡表

## T1 — 红灯测试（配置与脚本存在性）

- [x] 写 `server/src/test/java/com/ai/kb/shared/infrastructure/SchemaInitializationTest.java`：
  - 读取 `application.yml`，断言 `spring.sql.init.mode` 已配置且非 `never`。
  - 读取 classpath `schema.sql`，断言存在且包含 7 张业务表的 `CREATE TABLE IF NOT EXISTS`。
  - 断言 `schema.sql` 含 `CREATE EXTENSION IF NOT EXISTS vector` 与 hnsw 索引。
- [x] 捕获红灯：`mvn -Dtest=SchemaInitializationTest test` exit 1。

## T2 — 实现幂等 schema 初始化

- [x] 新增 `server/src/main/resources/schema.sql`：从 `docs/docker/init.sql` 提取全部 DDL
      （扩展、7 张表、3 个索引、幂等种子数据），全部使用 `IF NOT EXISTS` / `ON CONFLICT DO NOTHING`。
- [x] `application.yml` 增加 `spring.sql.init.mode=always`、`schema-locations=classpath:schema.sql`、
      `continue-on-error=false`。
- [x] `server/src/test/resources/application.properties` 增加 `spring.sql.init.mode=never`，
      避免 H2 测试执行 PG 专用 DDL。
- [x] 定向测试转绿。

## T3 — 当前 PG 库补齐 + 真实性验证

- [ ] 用只读探针确认当前库缺表（已记录于 proposal）。
- [ ] 用 JDBC 执行 classpath `schema.sql`（同一份脚本）到当前库，退出码 0。
- [ ] 复跑探针：7 张表全部存在；再次执行脚本 exit 0（幂等）。
- [ ] 证据写入 `openspec/changes/KB-FIX-002/evidence.md`。

## T4 — G4 收口

- [ ] 后端全量测试 + JaCoCo 覆盖率不低于 90.1%。
- [ ] 前端测试、类型检查、构建。
- [ ] 静态门禁（staged + dupes）。
- [ ] G4.5 合并需用户确认。
