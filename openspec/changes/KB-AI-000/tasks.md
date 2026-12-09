# KB-AI-000 Tasks

## T1 依赖核验与 DDD 包骨架
- 范围文件：`server/pom.xml`、`server/src/main/java/com/ai/kb/**`、`api-verify.md`、`contract.md`
- 依赖：无
- 步骤：
  1. 写 `pom.xml`（BOM 导入 SAA + Extensions + Spring AI；依赖版本由 BOM 管理）。
  2. `mvn dependency:go-offline` 拉取（带 TLS 绕开参数）。
  3. `javap` 核验 `ChatClient` / `DashScopeChatModel` / `EmbeddingModel` / `ReactAgent` / `CompiledGraph` 签名，写 `api-verify.md`。
  4. 建 8 个限界上下文包骨架 + 启动类 + `ApplicationContextStartupTest`（可先只做 T1 的骨架部分，健康端点在 T2）。
- 验证：`mvn -f server/pom.xml -q -DskipTests package` exit 0；lint staged 零 block。
- DoD：pom 版本全来自 BOM；api-verify.md 有真实 javap 输出；domain 层无 Spring/SDK import。
- commit: `feat(KB-AI-000): T1 依赖核验与 DDD 包骨架`

## T2 配置与编排骨架
- 范围文件：`.env.example`、`server/src/main/resources/application.yml`、`docker-compose.yml`、`docs/docker/init.sql`、`server/Dockerfile`、`client/**`、`README.md`、`server/src/main/java/com/ai/kb/shared/interfaces/HealthController.java`（及 T1 上下文测试的 health 断言）
- 依赖：T1
- 步骤：
  1. `.env.example` 按 contract 键名表；`application.yml` 全部 `${KEY:default}`。
  2. compose 4 服务 + healthcheck + env_file + 卷；init.sql 含 `CREATE EXTENSION vector`。
  3. client 最小 Vue3+Vite+TS 骨架（`npm run build` 可过）。
  4. `HealthController` + 启动测试；README 骨架（唯一权威入口）。
- 验证：`mvn -q test`/`package`；`docker compose --env-file .env.example config`；`cd client && npm run build`；lint 零 block。
- DoD：四验证全绿；契约逐字段对齐 contract.md；无密钥入库。
- commit: `feat(KB-AI-000): T2 配置与编排骨架`

## G4 收口
- 全量测试 + 覆盖率基线记录 + lint（含 --dupes）+ 契约对齐 + 证据汇总 → `evidence.md`
- 本地 `--no-ff` 合并回 dev（不 push）
