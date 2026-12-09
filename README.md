# AI 智能知识库系统

Java 后端转 AI 应用开发实战项目：标准 Spring AI Alibaba 知识库 + Agent。

> 当前阶段：KB-AI-000 骨架（依赖基线 / DDD 分包 / 编排配置）。业务能力从 KB-AI-001（Day1 LlmClient）起逐日实现。
> 技术方案与开发计划：`F:/WorkBuddy/ai-knowledge-base-upgrade/技术方案-v2.md`、`开发计划-v2.md`。

## 技术栈

- 后端：Java 17 · Spring Boot 4.2.0 · Spring AI 2.1.0 · Spring AI Alibaba 2.1.0.1
- 存储：PostgreSQL + pgvector（向量 + 业务数据 + Agent 状态）、MinIO（原始文件）
- 前端：Vue 3 + Vite + TypeScript + Pinia + Element Plus
- 部署：本地 `main()` 启动；发布 `docker-compose` 编排

## 一键启动（Docker Compose，推荐）

```bash
cp .env.example .env        # 按需填入密钥；骨架阶段可全部留空（mock）
docker compose up -d --build
curl http://localhost:8080/api/health   # {"status":"UP"}
```

前端：`http://localhost:3000`。数据库 `postgres:5432`、MinIO 控制台 `http://localhost:9001`。

## 本地开发（main 启动）

前置：本地 PostgreSQL（含 pgvector 扩展）与 MinIO，或仅跑后端用 H2 冒烟测试。

```bash
# 后端
mvn -f server/pom.xml -DskipTests package
java -jar server/target/knowledge-base-1.0.0.jar

# 前端
cd client && npm install && npm run dev
```

## 验证命令

```bash
mvn -f server/pom.xml test                          # 后端测试
mvn -f server/pom.xml -DskipTests package           # 后端打包
docker compose --env-file .env.example config        # 编排校验
cd client && npm run build                           # 前端构建
```

## 目录约定

```
server/src/main/java/com/ai/kb/<context>/{domain,application,infrastructure,interfaces}
context ∈ shared | identity | modelgateway | knowledge | retrieval | conversation | agent | evaluation
```

`domain` 层禁止依赖 Spring / SDK；跨层依赖方向：interfaces → application → domain ← infrastructure。

## 分支

- `dev`：集成分支（本地）
- `feat/KB-AI-0xx`：变更分支，一卡一 commit，G4 后本地 `--no-ff` 合并
- `archive/dev-legacy-20261209`：旧实现归档（只读参考）

不 push、不打 tag、不部署生产，除非用户明确确认。
