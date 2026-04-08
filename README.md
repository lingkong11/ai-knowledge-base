# AI知识库系统

> 企业级文档智能管理 + RAG检索增强智能问答
> **技术架构**：内存向量存储（替代外部向量数据库，降低运维门槛）

[![Java](https://img.shields.io/badge/Java-17-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-green)](https://spring.io/)
[![Vue](https://img.shields.io/badge/Vue-3-42b883)](https://vuejs.org/)
[![License](https://img.shields.io/badge/License-MIT-blue)]()

## ✨ 核心功能

- 🔐 **JWT用户认证** — 注册/登录/Token刷新/权限管理（RBAC）
- 📄 **多格式文档解析** — 支持 PDF/Word/Excel/Markdown/TXT/HTML
- ✂️ **智能切片** — 可配置切片大小和重叠度，语义连贯
- 🔢 **内存向量存储** — 无外部依赖，支持千万级向量检索（内存充足时）
- 🔍 **RAG检索增强** — 基于向量检索的精准知识问答
- 💬 **对话式交互** — 多轮对话，上下文记忆，来源引用
- 🛡️ **权限控制** — 知识库属主/编辑者/查看者三级权限
- 🚀 **一键启动** — 原生启动，无需Docker（可选Docker部署）

## 🏗️ 系统架构

```
┌─────────────────────────────────────────────────────────────┐
│                        Client (Vue 3)                       │
│              http://localhost:3000                          │
└──────────────────────┬──────────────────────────────────────┘
                       │ REST API + JWT Auth
┌──────────────────────▼──────────────────────────────────────┐
│                    Server (Spring Boot)                     │
│                   http://localhost:8080                     │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐      │
│  │ Auth模块      │  │ KB模块        │  │ Document模块 │      │
│  │ JWT + BCrypt │  │ CRUD + 权限   │  │ 解析+切片    │      │
│  └──────────────┘  └──────────────┘  └──────────────┘      │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐      │
│  │ RAG模块       │  │ Embedding    │  │ Admin模块     │      │
│  │ 检索+生成     │  │ 内存向量存储  │  │ 用户管理      │      │
│  └──────────────┘  └──────────────┘  └──────────────┘      │
└──────────────────────┬──────────────────────────────────────┘
                       │ JDBC / JPA
┌──────────────────────▼──────────────────────────────────────┐
│                   PostgreSQL (localhost:5432)                │
│          knowledge_base / users / documents / ...            │
└─────────────────────────────────────────────────────────────┘
```

**技术栈**：
- 后端：Spring Boot 3.2 + Java 17 + Spring Security + JWT (JJWT 0.12)
- 前端：Vue 3 + TypeScript + Element Plus + Pinia
- 数据库：PostgreSQL 15+
- 向量存储：**内存向量**（无外部依赖）
- 文档解析：Apache Tika 2.9

## 🚀 快速开始

### 环境要求

| 软件 | 版本 | 说明 |
|------|------|------|
| JDK | 17+ | [下载地址](https://adoptium.net/) |
| Node.js | 18+ | [下载地址](https://nodejs.org/) |
| PostgreSQL | 15+ | [下载地址](https://www.postgresql.org/) |

### 1. 数据库准备

```sql
-- 登录 PostgreSQL
psql -U postgres

-- 创建数据库（PostgreSQL 需允许本地 trusted 认证）
CREATE DATABASE knowledge_base;
\q
```

### 2. 后端启动

```bash
cd server

# 方式一：Maven（首次下载依赖约3分钟）
mvn spring-boot:run

# 方式二：打包后运行
mvn clean package -DskipTests
java -jar target/knowledge-base-1.0.0.jar
```

**环境变量配置（可选）**：
```bash
# Embedding API（不配置则使用 Mock 模式）
export EMBEDDING_API_KEY=your_key

# LLM API（不配置则返回 Mock 回答）
export LLM_API_KEY=your_key

# JWT 密钥（生产环境务必修改，默认值仅用于测试）
export JWT_SECRET=your-256bit-secret-key
```

### 3. 前端启动

```bash
cd client
npm install
npm run dev
```

### 4. 访问系统

- 前端界面：http://localhost:3000
- 后端API：http://localhost:8080
- 健康检查：http://localhost:8080/api/health

---

## 📁 项目结构

```
ai-knowledge-base/
├── server/                          # 后端服务
│   └── src/main/java/com/ai/kb/
│       ├── entity/                  # 实体类（JPA）
│       │   ├── User.java            # 用户（含角色/状态枚举）
│       │   ├── KnowledgeBase.java   # 知识库
│       │   ├── Document.java        # 文档
│       │   ├── DocumentChunk.java   # 文档切片
│       │   ├── ChatSession.java     # 对话会话
│       │   ├── ChatMessage.java     # 对话消息
│       │   └── KnowledgeBasePermission.java  # 权限
│       ├── repository/              # JPA Repository
│       ├── service/                 # 业务逻辑
│       │   ├── AuthService.java     # 认证服务（注册/登录/Token）
│       │   ├── KnowledgeBaseService.java  # 知识库（含权限过滤）
│       │   ├── DocumentService.java # 文档处理（解析/切片/向量化）
│       │   ├── EmbeddingService.java  # 向量服务（内存存储）
│       │   ├── RAGService.java      # RAG检索增强生成
│       │   └── KbPermissionService.java  # 权限服务
│       ├── controller/              # REST控制器
│       │   ├── AuthController.java  # 认证接口
│       │   ├── KnowledgeBaseController.java  # 知识库接口
│       │   ├── DocumentController.java       # 文档接口
│       │   ├── RAGController.java   # 问答接口
│       │   ├── HealthController.java  # 健康检查
│       │   └── AdminController.java  # 管理后台接口
│       ├── config/                  # Spring配置
│       │   ├── SecurityConfig.java  # Spring Security + JWT Filter
│       │   └── GlobalExceptionHandler.java  # 全局异常处理
│       ├── dto/                     # 数据传输对象
│       ├── utils/                   # 工具类
│       │   └── JwtUtils.java       # JWT生成/解析/验证
│       └── security/
│           └── JwtAuthFilter.java   # JWT认证过滤器
├── client/                          # 前端服务
│   └── src/
│       ├── api/                    # API封装
│       ├── stores/                 # Pinia状态管理
│       │   ├── user.ts             # 用户/Toke状态
│       │   └── ...
│       ├── views/                  # 页面组件
│       │   ├── LoginView.vue       # 登录/注册页
│       │   ├── KnowledgeList.vue   # 知识库列表
│       │   ├── DocumentList.vue    # 文档管理
│       │   ├── ChatView.vue        # 智能问答
│       │   └── SettingsView.vue    # 系统设置
│       └── router/                 # Vue Router
├── docs/                           # 文档目录
│   ├── PRD-2026-v2.0.md           # 需求文档 v2.0
│   ├── UI-DESIGN-v2.0.md          # UI设计规范 v2.0
│   └── PROJECT-PLAN-v2.0.md       # 开发排期 v2.0
├── docker-compose.yml              # Docker编排（简化版）
└── README.md
```

---

## 🔐 认证与权限

### JWT Token 机制

```
登录成功返回：
{
  "accessToken": "eyJhbG...",   // 有效期2小时
  "refreshToken": "eyJhbG...", // 有效期7天
  "tokenType": "Bearer",
  "expiresIn": 7200,
  "user": { id, username, email, role }
}

请求示例：
curl -H "Authorization: Bearer eyJhbG..." http://localhost:8080/api/knowledge
```

### 权限模型（RBAC）

| 角色 | 说明 |
|------|------|
| ADMIN | 系统管理员，可管理所有用户和知识库 |
| USER | 普通用户，仅能管理自己的知识库 |

**知识库权限**：

| 权限级别 | 可做 |
|----------|------|
| OWNER（属主） | 查看/编辑/删除/授权/管理 |
| EDITOR（编辑） | 查看/上传文档/编辑配置 |
| VIEWER（查看） | 仅查看和问答 |

---

## 📊 API 接口文档

### 认证接口

| 方法 | 路径 | 说明 | 认证 |
|------|------|------|------|
| POST | /api/auth/register | 用户注册 | ❌ |
| POST | /api/auth/login | 用户登录 | ❌ |
| POST | /api/auth/refresh | 刷新Token | ❌ |
| GET | /api/auth/me | 当前用户信息 | ✅ |
| POST | /api/auth/logout | 登出 | ✅ |

### 知识库管理

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| GET | /api/knowledge | 获取知识库列表 | ✅ |
| POST | /api/knowledge | 创建知识库 | ✅ |
| GET | /api/knowledge/{id} | 知识库详情 | ✅ ACCESS |
| PUT | /api/knowledge/{id} | 更新知识库 | ✅ EDITOR |
| DELETE | /api/knowledge/{id} | 删除知识库 | ✅ OWNER |
| GET | /api/knowledge/{id}/permissions | 权限列表 | ✅ OWNER |
| POST | /api/knowledge/{id}/permissions | 授予权限 | ✅ OWNER |
| DELETE | /api/knowledge/{id}/permissions/{userId} | 撤销权限 | ✅ OWNER |

### 文档管理

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | /api/documents/upload | 上传文档 | ✅ EDITOR |
| GET | /api/documents | 文档列表 | ✅ ACCESS |
| GET | /api/documents/{id} | 文档详情 | ✅ ACCESS |
| GET | /api/documents/{id}/chunks | 切片列表 | ✅ ACCESS |
| DELETE | /api/documents/{id} | 删除文档 | ✅ EDITOR |
| POST | /api/documents/batch-delete | 批量删除 | ✅ EDITOR |

### RAG问答

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | /api/chat/session | 创建会话 | ✅ ACCESS |
| GET | /api/chat/sessions | 会话列表 | ✅ ACCESS |
| POST | /api/chat/query | 知识问答 | ✅ ACCESS |
| GET | /api/chat/session/{id}/history | 会话历史 | ✅ ACCESS |
| DELETE | /api/chat/session/{id} | 删除会话 | ✅ EDITOR |

---

## 🛠️ 配置说明

### application.yml 主要配置

```yaml
# JWT配置
jwt:
  secret: ${JWT_SECRET:your-256bit-secret-key}
  expiration-ms: 7200000      # 2小时
  refresh-expiration-ms: 604800000  # 7天

# Embedding配置
embedding:
  api:
    url: https://api.openai.com/v1/embeddings
    key: ${EMBEDDING_API_KEY:}
  model: text-embedding-ada-002

# LLM配置
llm:
  api:
    url: https://api.deepseek.com/v1/chat/completions
    key: ${LLM_API_KEY:}
  model: deepseek-chat
```

---

## 🐳 Docker 部署（可选）

```bash
# 仅需 PostgreSQL + 应用服务（无 Milvus 依赖）
docker-compose up -d

# 查看日志
docker-compose logs -f
```

---

## 📖 使用流程

### 1. 注册登录

1. 访问 http://localhost:3000
2. 首次使用：点击「注册」创建账号
3. 已有账号：直接登录

### 2. 创建知识库

1. 点击「新建知识库」
2. 填写名称、描述，配置切片参数
3. 点击确定

### 3. 上传文档

1. 进入知识库
2. 点击上传文档（支持PDF/Word/Markdown等）
3. 系统自动解析切片并向量化

### 4. 智能问答

1. 进入「智能问答」页面
2. 选择知识库
3. 输入问题，AI基于文档内容回答
4. 可查看答案的参考来源

---

## 📄 文档

- [需求文档 PRD v2.0](docs/PRD-2026-v2.0.md)
- [UI设计规范 v2.0](docs/UI-DESIGN-v2.0.md)
- [开发排期计划 v2.0](docs/PROJECT-PLAN-v2.0.md)

---

## 🔒 安全建议

1. 生产环境务必修改 `jwt.secret` 为强密钥
2. 生产环境配置 PostgreSQL 密码
3. 配置 HTTPS 访问
4. API 密钥妥善保管，不要提交到代码仓库

---

**版本**: v2.0.0  
**License**: MIT
