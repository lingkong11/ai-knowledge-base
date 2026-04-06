# AI知识库系统 - 本地配置启动文档

> 详细指导在本地环境启动AI知识库系统

**文档版本**: 1.0  
**更新时间**: 2026-04-06  
**适用**: 开发测试环境

---

## 📋 一、环境要求

### 1.1 基础环境

| 要求 | 规格 | 说明 |
|------|------|------|
| 操作系统 | Windows 10/11 或 macOS/Linux | 推荐Windows |
| 内存 | ≥8GB | Docker运行需要 |
| 磁盘空间 | ≥20GB | 镜像+数据存储 |
| Docker | ≥20.10 | 容器运行环境 |
| Docker Compose | ≥2.0 | 服务编排 |

### 1.2 检查Docker安装

```powershell
# 检查Docker版本
docker --version

# 检查Docker Compose版本
docker-compose --version

# 检查Docker运行状态
docker ps
```

如果未安装，请先安装 [Docker Desktop](https://www.docker.com/products/docker-desktop)

---

## 📁 二、项目准备

### 2.1 获取项目代码

项目位置: `D:\QClaw_workspace\ai-knowledge-base\`

如果本地不存在，请复制完整项目文件夹。

### 2.2 目录结构

```
ai-knowledge-base/
├── server/                    # 后端服务
│   ├── src/
│   ├── pom.xml
│   └── Dockerfile
├── client/                   # 前端服务
│   ├── src/
│   ├── package.json
│   └── Dockerfile
├── docs/                     # 文档目录
├── docker-compose.yml         # Docker编排
├── README.md
└── .gitignore
```

---

## ⚙️ 三、配置说明

### 3.1 API密钥配置（可选）

系统支持Mock模式（无需API密钥），但配置真实密钥可获得更好的体验。

**方式一：环境变量（推荐）**

```powershell
# Windows PowerShell
$env:EMBEDDING_API_KEY="your-embedding-api-key"
$env:LLM_API_KEY="your-llm-api-key"

# Windows CMD
set EMBEDDING_API_KEY=your-embedding-api-key
set LLM_API_KEY=your-llm-api-key
```

**方式二：修改配置文件**

编辑 `server/src/main/resources/application.yml`：

```yaml
# 配置示例（已有默认值，可直接运行）
embedding:
  api:
    url: https://api.openai.com/v1/embeddings
    key: ${EMBEDDING_API_KEY:}  # 在此填入密钥
  model: text-embedding-ada-002
  provider: openai

llm:
  api:
    url: https://api.deepseek.com/v1/chat/completions
    key: ${LLM_API_KEY:}  # 在此填入密钥
  model: deepseek-chat
  provider: deepseek
```

**支持的API服务**：

| 服务 | 模型 | 获取方式 |
|------|------|----------|
| OpenAI | text-embedding-ada-002 | https://platform.openai.com/api-keys |
| DeepSeek | deepseek-embed | https://platform.deepseek.com/api-keys |

### 3.2 端口配置

默认端口（如需修改请编辑docker-compose.yml）：

| 服务 | 端口 | 说明 |
|------|------|------|
| 前端 | 3000 | http://localhost:3000 |
| 后端 | 8080 | http://localhost:8080 |
| PostgreSQL | 5432 | 数据库 |
| Milvus | 19530 | 向量数据库 |
| MinIO | 9000 | 文件存储 |

---

## 🚀 四、启动步骤

### 4.1 方式一：Docker Compose一键启动（推荐）

```powershell
# 1. 进入项目目录
cd D:\QClaw_workspace\ai-knowledge-base

# 2. 启动所有服务（后台运行）
docker-compose up -d

# 3. 查看服务状态
docker-compose ps

# 4. 查看日志（可选）
docker-compose logs -f
```

**预期输出**：

```
NAME                IMAGE                    STATUS
kb-postgres        postgres:15-alpine       Up
kb-etcd            quay.io/coreos/etcd      Up
kb-minio           minio/minio              Up
kb-milvus          milvusdb/milvus          Up
kb-server          kb-server                Up
kb-client          kb-client                Up
```

### 4.2 方式二：手动启动服务

如果只想启动部分服务：

```powershell
# 只启动数据库和向量服务（不启动前端）
docker-compose up -d postgres etcd minio milvus server
```

### 4.3 验证服务启动

```powershell
# 检查所有容器状态
docker ps

# 检查端口是否监听
netstat -an | findstr "3000 8080 5432 19530 9000"
```

---

## ✅ 五、功能验证

### 5.1 访问界面

| 服务 | 地址 | 说明 |
|------|------|------|
| 前端界面 | http://localhost:3000 | Web界面 |
| 后端API | http://localhost:8080 | REST API |
| API文档 | http://localhost:8080/api/knowledge | 健康检查 |

### 5.2 功能测试

#### 测试1：知识库管理

```powershell
# 创建知识库
curl -X POST http://localhost:8080/api/knowledge ^
  -H "Content-Type: application/json" ^
  -d "{\"name\":\"测试知识库\",\"description\":\"测试描述\",\"chunkSize\":500,\"chunkOverlap\":50}"

# 获取知识库列表
curl http://localhost:8080/api/knowledge
```

#### 测试2：文档上传

1. 打开浏览器访问 http://localhost:3000
2. 点击「新建知识库」
3. 上传一个PDF/Word文档
4. 观察处理状态（处理中→已完成）

#### 测试3：智能问答

1. 进入「智能问答」页面
2. 选择知识库
3. 发送问题，如「这个文档的主要内容是什么？」
4. 查看回答和参考来源

---

## 🛠️ 六、常见问题

### Q1: Docker启动失败

**症状**: `Error starting userland proxy`

**解决**:
```powershell
# 检查端口占用
netstat -ano | findstr "3000 8080 5432 19530 9000"

# 关闭占用端口的程序，或修改docker-compose.yml中的端口映射
```

### Q2: Milvus连接失败

**症状**: `Connection refused` 或 `Milvus service is not ready`

**解决**:
```powershell
# 等待Milvus完全启动（可能需要30秒）
docker-compose logs milvus

# 重启Milvus服务
docker-compose restart milvus
```

### Q3: 向量检索无结果

**原因**: Mock模式下使用随机向量，无法语义匹配

**解决**: 配置真实的Embedding API密钥

### Q4: LLM回答是Mock回答

**原因**: 未配置LLM API密钥

**解决**: 配置DeepSeek或OpenAI API密钥

### Q5: 前端页面空白

**解决**:
```powershell
# 检查前端容器日志
docker-compose logs client

# 重启前端服务
docker-compose restart client
```

### Q6: 文件上传失败

**检查**:
1. MinIO服务是否正常 (`docker-compose ps`)
2. 文件大小是否超过100MB限制

---

## 🔧 七、停止与清理

### 7.1 停止服务

```powershell
# 停止所有服务（保留数据）
docker-compose stop

# 停止并删除容器（保留数据）
docker-compose down
```

### 7.2 完全清理

```powershell
# 停止并删除容器+数据卷（慎用！）
docker-compose down -v
```

### 7.3 重新启动

```powershell
# 完全重启
docker-compose down
docker-compose up -d
```

---

## 📦 八、补充说明

### 8.1 数据存储位置

| 数据类型 | 存储位置 |
|----------|----------|
| PostgreSQL数据 | Docker卷 `postgres_data` |
| Milvus数据 | Docker卷 `milvus_data` |
| MinIO文件 | Docker卷 `minio_data` |
| 上传文件 | Docker卷 `upload_data` |

### 8.2 日志查看

```powershell
# 查看所有服务日志
docker-compose logs

# 查看后端日志
docker-compose logs server

# 查看前端日志
docker-compose logs client

# 实时查看
docker-compose logs -f
```

### 8.3 性能优化建议

- 首次启动需要下载Docker镜像，约3-5分钟
- 内存不足可关闭不需要的服务
- 长时间不使用可停止服务节省资源

---

## 📞 九、技术支持

如有问题，请检查：
1. Docker是否正常运行
2. 端口是否被占用
3. 内存是否充足（≥8GB）
4. 磁盘空间是否足够

---

**文档维护**: 马可行（AI Agent）  
**下次更新**: 项目正式交付后