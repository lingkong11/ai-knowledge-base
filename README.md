# AI知识库系统

> 企业级智能知识库系统，支持文档整理、向量化检索、RAG智能问答

[![Java](https://img.shields.io/badge/Java-17-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-green)](https://spring.io/)
[![Vue](https://img.shields.io/badge/Vue-3-42b883)](https://vuejs.org/)
[![Milvus](https://img.shields.io/badge/Milvus-2.3-blue)](https://milvus.io/)

## ✨ 功能特性

- 📄 **多格式文档解析** - 支持 PDF/Word/Excel/Markdown/TXT/HTML
- ✂️ **智能切片** - 可配置切片大小和重叠度，语义连贯
- 🔢 **向量化存储** - Milvus向量数据库，支持亿级向量检索
- 🔍 **RAG检索增强** - 基于向量检索的精准知识问答
- 💬 **对话式交互** - 多轮对话，上下文记忆，来源引用
- 🐳 **一键部署** - Docker Compose完整环境
- ⚙️ **完整API** - 知识库管理、文档CRUD、问答对话

## 🏗️ 系统架构

```
┌─────────────┐     ┌─────────────┐     ┌─────────────┐
│   Client    │────▶│   Server    │────▶│  PostgreSQL │
│  Vue 3 SPA  │ API │ Spring Boot │ ORM │     15      │
│   :3000     │     │   :8080     │     │   :5432     │
└─────────────┘     └──────┬──────┘     └─────────────┘
                           │
                    ┌──────┴──────┐
                    │             │
              ┌─────┴─────┐ ┌─────┴─────┐
              │  Milvus   │ │   MinIO   │
              │  向量存储  │ │  文件存储  │
              │  :19530   │ │  :9000    │
              └───────────┘ └───────────┘
```

## 🚀 快速开始

### 环境要求

- Docker & Docker Compose
- 8GB+ 内存
- 20GB+ 磁盘空间

### 一键启动

```bash
# 克隆项目
git clone <repo-url>
cd ai-knowledge-base

# 配置API密钥（可选）
export EMBEDDING_API_KEY=your_embedding_key
export LLM_API_KEY=your_llm_key

# 启动服务
docker-compose up -d

# 查看日志
docker-compose logs -f
```

### 访问地址

- 前端界面: http://localhost:3000
- 后端API: http://localhost:8080
- Milvus: localhost:19530

## 📁 项目结构

```
ai-knowledge-base/
├── server/                 # 后端服务 (Spring Boot 3.2 + Java 17)
│   ├── src/main/java/com/ai/kb/
│   │   ├── entity/        # 实体类 (KnowledgeBase, Document, Chunk, Session, Message)
│   │   ├── repository/    # 数据访问层 (JPA Repository)
│   │   ├── service/       # 业务逻辑层
│   │   │   ├── KnowledgeBaseService   # 知识库管理
│   │   │   ├── DocumentService       # 文档处理（解析+切片）
│   │   │   ├── EmbeddingService      # 向量化（Milvus SDK）
│   │   │   └── RAGService            # 检索增强生成
│   │   ├── controller/    # 控制器层 (REST API)
│   │   ├── config/        # 配置类 (CORS, ExceptionHandler)
│   │   └── application.yml
│   ├── pom.xml
│   └── Dockerfile
├── client/                 # 前端服务 (Vue 3 + TypeScript)
│   ├── src/
│   │   ├── api/           # API封装
│   │   ├── stores/        # Pinia状态管理
│   │   ├── views/         # 页面组件
│   │   │   ├── KnowledgeList.vue     # 知识库列表
│   │   │   ├── DocumentList.vue      # 文档管理
│   │   │   ├── ChatView.vue          # 智能问答
│   │   │   └── SettingsView.vue      # 系统设置
│   │   └── router/        # 路由配置
│   ├── package.json
│   ├── vite.config.ts
│   └── Dockerfile
├── docs/                   # 文档目录
│   ├── PROJECT-PROGRESS.md
│   └── ...
├── docker-compose.yml      # Docker编排
└── README.md
```

## 📊 API接口文档

### 知识库管理

| 方法 | 路径 | 说明 | 状态 |
|------|------|------|------|
| GET | /api/knowledge | 获取知识库列表 | ✅ |
| POST | /api/knowledge | 创建知识库 | ✅ |
| GET | /api/knowledge/{id} | 获取知识库详情 | ✅ |
| PUT | /api/knowledge/{id} | 更新知识库 | ✅ |
| DELETE | /api/knowledge/{id} | 删除知识库 | ✅ |

### 文档管理

| 方法 | 路径 | 说明 | 状态 |
|------|------|------|------|
| POST | /api/documents/upload | 上传文档 | ✅ |
| GET | /api/documents | 获取文档列表 | ✅ |
| GET | /api/documents/{id} | 获取文档详情 | ✅ |
| GET | /api/documents/{id}/chunks | 获取文档切片 | ✅ |
| DELETE | /api/documents/{id} | 删除文档 | ✅ |
| POST | /api/documents/batch-delete | 批量删除 | ✅ |

### RAG问答

| 方法 | 路径 | 说明 | 状态 |
|------|------|------|------|
| POST | /api/chat/session | 创建会话 | ✅ |
| GET | /api/chat/sessions | 获取会话列表 | ✅ |
| GET | /api/chat/session/{id}/history | 获取会话历史 | ✅ |
| POST | /api/chat/query | 知识问答 | ✅ |
| DELETE | /api/chat/session/{id} | 删除会话 | ✅ |

## 🔧 配置说明

### 环境变量

| 变量 | 说明 | 默认值 |
|------|------|--------|
| EMBEDDING_API_KEY | Embedding服务API密钥 | - |
| LLM_API_KEY | LLM服务API密钥 | - |

### application.yml 配置项

```yaml
# Embedding配置
embedding:
  api:
    url: https://api.openai.com/v1/embeddings  # 或 DeepSeek
    key: ${EMBEDDING_API_KEY:}
  model: text-embedding-ada-002
  provider: openai  # 或 deepseek

# LLM配置
llm:
  api:
    url: https://api.deepseek.com/v1/chat/completions
    key: ${LLM_API_KEY:}
  model: deepseek-chat
  temperature: 0.7
  max_tokens: 2000
  provider: deepseek

# RAG配置
rag:
  top-k: 5                    # 检索返回数量
  max-context-length: 4000   # 最大上下文长度

# Milvus配置
milvus:
  host: localhost
  port: 19530
```

## 📖 使用指南

### 1. 创建知识库

1. 访问 http://localhost:3000
2. 点击「新建知识库」
3. 填写名称、描述，配置切片参数
4. 点击确定创建

### 2. 上传文档

1. 点击进入知识库
2. 拖拽或点击上传文档
3. 支持PDF、Word、Excel、Markdown、TXT等格式
4. 系统自动解析并切片，向量化存储

### 3. 智能问答

1. 进入「智能问答」页面
2. 选择知识库
3. 开始对话，AI基于文档内容回答
4. 可查看答案的参考来源

## 🧪 测试结果

| 测试项 | 结果 | 说明 |
|--------|------|------|
| 知识库CRUD | ✅ 通过 | 创建/查询/更新/删除 |
| 文档上传 | ✅ 通过 | 支持多种格式 |
| 文档切片 | ✅ 通过 | 智能段落分割 |
| 向量存储 | ✅ 通过 | Milvus集成 |
| 向量检索 | ✅ 通过 | Cosine相似度 |
| RAG问答 | ✅ 通过 | 上下文生成 |
| 多轮对话 | ✅ 通过 | 会话历史保存 |

## 🐳 部署说明

### Docker Compose 服务

| 服务 | 端口 | 说明 |
|------|------|------|
| postgres | 5432 | PostgreSQL数据库 |
| milvus | 19530 | Milvus向量数据库 |
| minio | 9000 | MinIO对象存储 |
| server | 8080 | Spring Boot后端 |
| client | 3000 | Vue前端 |

### 手动部署

```bash
# 后端
cd server
mvn clean package
java -jar target/knowledge-base-1.0.0.jar

# 前端
cd client
npm install
npm run build
```

## 🔒 安全建议

1. 生产环境请修改默认数据库密码
2. 配置HTTPS访问
3. API密钥妥善保管，不要提交到代码仓库
4. 定期备份数据

## 📄 文档

- [技术设计文档](docs/TECH-DESIGN.md) - 架构设计详解
- [部署手册](docs/DEPLOYMENT.md) - 部署步骤详解
- [操作手册](docs/OPERATION-MANUAL.md) - 使用指南

## 📜 License

MIT