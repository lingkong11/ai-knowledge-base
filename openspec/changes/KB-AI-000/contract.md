# KB-AI-000 Contract — 配置与编排冻结

> 本文件是 KB-AI-001 起所有卡片必须遵守的契约基线。变更需走 change。

## 1. 环境变量（`.env.example` 键名表，值不入库）

| 键 | 用途 | 默认/占位 |
|---|---|---|
| `SERVER_PORT` | 后端端口 | `8080` |
| `SPRING_DATASOURCE_URL` | JDBC URL | `jdbc:postgresql://localhost:5432/knowledge_base?stringtype=unspecified` |
| `POSTGRES_PASSWORD` | 数据库密码 | 空（本地 trusted） |
| `POSTGRES_DB` | 数据库名 | `knowledge_base` |
| `JWT_SECRET` | JWT 签名密钥 | 空（骨架阶段不启用鉴权） |
| `LLM_PROVIDER` | `dashscope`/`openai`/`mock` | `mock` |
| `LLM_API_KEY` | LLM 密钥 | 空 |
| `LLM_MODEL` | 模型名 | `qwen-plus` |
| `LLM_TEMPERATURE` | 温度 | `0.7` |
| `LLM_MAX_TOKENS` | 最大输出 | `2000` |
| `EMBEDDING_PROVIDER` | 向量模型 provider | `mock` |
| `EMBEDDING_API_KEY` | 向量密钥 | 空 |
| `EMBEDDING_MODEL` | 向量模型 | `text-embedding-v3` |
| `EMBEDDING_DIM` | 向量维度 | `1024` |
| `RAG_TOP_K` | 召回条数 | `5` |
| `RAG_MAX_CONTEXT` | 上下文长度上限 | `4000` |
| `MINIO_ENDPOINT` / `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` / `MINIO_BUCKET` | 对象存储 | `http://localhost:9000` / `minioadmin` / 空 / `knowledge-base` |

> 规则：`.env.example` 只含占位/空值；`.env` 真实密钥 gitignore；密钥不出现在日志/prompt/卡片/测试输入。

## 2. `application.yml` 占位符
所有可变配置必须用 `${KEY:default}` 形式；`server.port` 统一 `${SERVER_PORT:8080}`；datasource URL 用 `${SPRING_DATASOURCE_URL:...}`（容器内默认 `postgres:5432`）。

## 3. compose 契约
| 服务 | 镜像/构建 | 端口 | healthcheck | 依赖 |
|---|---|---|---|---|
| postgres | `pgvector/pgvector:pg16` | 5432 | `pg_isready` | — |
| minio | `minio/minio:<固定tag>` | 9000/9001 | `/minio/health/live` | — |
| server | `server/Dockerfile` | 8080 | `/api/health` | postgres healthy, minio healthy |
| client | `client/Dockerfile` + nginx | 3000→80 | — | server |

- `env_file: .env` 一次性透传（禁止逐条遗漏）；nginx `/api` 反代 `server:8080` 且 `proxy_buffering off`（SSE 必需，KB-AI-001 起生效）。
- 卷：`postgres_data`、`minio_data`。

## 4. 包结构契约（DDD 分层，编译期约束）
```
com.ai.kb.<context>/{domain,application,infrastructure,interfaces}
context ∈ {shared, identity, modelgateway, knowledge, retrieval, conversation, agent, evaluation}
```
- `domain` 只允许依赖 JDK + 本上下文 domain；禁止 import `org.springframework.*`、`com.alibaba.*`、`jakarta.persistence.*`。
- 应用层依赖 domain 端口接口；基础设施实现端口；接口层只调应用用例。
- 启动类 `com.ai.kb.KnowledgeBaseApplication`。

## 5. 启动契约
- `GET /api/health` → `{"status":"UP"}`（骨架阶段即可用）。
- `ApplicationContextStartupTest`：无外部服务（DB/MinIO/LLM key 为空）时 Spring 上下文可加载。
