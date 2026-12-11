# KB-FIX-002 — 业务表未初始化导致 PSQLException「关系 kb_user 不存在」

- 类型：Repair-Bug（新环境无法启动业务流程，属部署可复现缺陷）
- 日期：2026-12-11
- 状态：G1 规格已冻结，待实现

## 现象

本机 PostgreSQL 16.16 启动应用后，注册/登录接口报：

```text
org.postgresql.util.PSQLException: 错误: 关系 "kb_user" 不存在
```

只读探针确认：`knowledge_base` 库里**只有** LangGraph 自动建的 `graphcheckpoint` / `graphthread` 等 10 张 checkpoint 表；
`kb_user` / `kb_tenant` / `prompt_spec` / `api_call_log` / `knowledge_base` / `document` / `document_chunk`
**全部不存在**。

## 根因

1. 项目**零 JPA 实体**，`spring.jpa.hibernate.ddl-auto=update` 不会创建任何业务表。
2. 唯一建表入口是 `docs/docker/init.sql`，由 `docker-compose.yml` 挂载到
   `/docker-entrypoint-initdb.d/01-init.sql`；PostgreSQL 官方镜像**仅在数据目录首次初始化时执行**该目录脚本。
3. 用户本机直连 PG（非 compose），从未执行过 `init.sql`，因此所有业务表缺失。
   报错的 `kb_user` 只是登录链路第一个被访问的表。
4. `pg_available_extensions` 显示 `vector` 可安装但未安装，当前用户 `postgres` 为超级用户，具备建表与建扩展权限。

## 目标

1. 新增应用启动时自动执行的幂等 schema 初始化：无论用 compose 还是本机 PG，
   启动后 `kb_user` / `kb_tenant` / `prompt_spec` / `api_call_log` / `knowledge_base` /
   `document` / `document_chunk` 及相关索引全部存在，且可重复启动不报错。
2. 保留 `docs/docker/init.sql` 作为独立的一次性引导脚本，但不再成为业务表可用性的唯一依赖。
3. 对已存在的旧库（如当前 `knowledge_base`）执行同一份幂等 DDL 完成补齐，不丢数据。

## 非目标

- 不改任何业务代码、接口契约、domain 模型或前端。
- 不引入 Flyway / Liquibase 等新依赖（用 Spring Boot 原生 `spring.sql.init`）。
- 不改 `document_chunk.embedding` 的 1024 维与 hnsw 索引定义。
- 不 push、不打 tag、不部署；合并需用户单独确认。

## 验收

- 失败测试先红：断言应用具备 SQL 初始化配置、classpath 下存在幂等 `schema.sql`、
  且脚本覆盖全部 7 张业务表的 `CREATE TABLE IF NOT EXISTS`。
- 实现后定向测试转绿；后端全量测试 exit 0，覆盖率不低于当前 90.1%。
- 在当前真实 PG 上执行同一份 DDL：7 张业务表全部存在，重复执行 exit 0（幂等）。
- 真实注册 → 登录 → 建库 → 上传 → 列表 全链路 HTTP smoke 通过。
- 前端测试、`vue-tsc`、`vite build`、lint（staged + dupes）全绿。

## SHALL 行为

- WHEN 应用以 PostgreSQL 启动 THEN SHALL 自动执行 classpath `schema.sql` 完成幂等建表。
- WHEN 业务表已存在 THEN 重复启动 SHALL NOT 报错、SHALL NOT 覆盖已有数据。
- WHEN 使用 H2 测试环境 THEN SHALL 跳过该初始化（由测试 profile 关闭）。
- WHEN `docs/docker/init.sql` 与 `schema.sql` 同时存在 THEN 两者 SHALL 幂等兼容。

## 授权

用户 2026-12-11 报告 `关系 "kb_user" 不存在` 并要求「继续完成未完成的任务」。
本轮授权定位与修复该缺陷、在当前库执行幂等 DDL；未授权 push、tag、部署。
