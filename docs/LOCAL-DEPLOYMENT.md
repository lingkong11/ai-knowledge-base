# AI知识库系统 - 本地原生启动文档

> 不使用Docker，直接在本地运行所有服务

**文档版本**: 1.0  
**更新时间**: 2026-04-06

---

## 📋 一、环境要求

### 1.1 基础软件

| 软件 | 版本 | 说明 |
|------|------|------|
| JDK | 17+ | Java运行环境 |
| Node.js | 18+ | 前端构建 |
| npm | 9+ | 前端包管理 |
| PostgreSQL | 15+ | 关系数据库 |
| Milvus | 2.3+ | 向量数据库（可选，Mock模式可跳过） |

### 1.2 环境检查

```powershell
# 检查Java版本
java -version

# 检查Node版本
node -v

# 检查npm版本
npm -v

# 检查PostgreSQL（需先安装）
psql --version
```

---

## 🗄️ 二、数据库准备

### 2.1 安装PostgreSQL

**Windows**:
1. 下载 [PostgreSQL 15](https://www.postgresql.org/download/windows/)
2. 安装时设置端口：5432
3. 设置用户名：postgres，密码：postgres

**macOS**:
```bash
brew install postgresql@15
brew services start postgresql@15
```

### 2.2 创建数据库

```sql
-- 登录PostgreSQL
psql -U postgres

-- 创建数据库
CREATE DATABASE knowledge_base;

-- 退出
\q
```

---

## 🔢 三、Milvus安装（可选）

### 3.1 使用Lite版本（推荐）

Milvus Lite可直接作为嵌入式库使用，无需单独安装服务。

编辑 `server/pom.xml`，替换Milvus依赖：

```xml
<!-- 替换为Milvus Lite -->
<dependency>
    <groupId>io.milvus</groupId>
    <artifactId>milvus-sdk-java</artifactId>
    <version>2.3.4</version>
</dependency>
```

> **注意**：如使用Milvus Lite，向量功能将以Mock模式运行。

### 3.2 如果需要完整Milvus

可以单独下载Milvus standalone：

```powershell
# Windows安装Milvus（需要WSL或虚拟机）
# 推荐使用Milvus Lite或跳过向量功能
```

---

## ⚙️ 四、后端启动

### 4.1 准备后端代码

```powershell
# 进入项目目录
cd D:\QClaw_workspace\ai-knowledge-base\server
```

### 4.2 配置数据库连接

编辑 `src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/knowledge_base
    username: postgres
    password: postgres
  jpa:
    hibernate:
      ddl-auto: update
```

### 4.3 安装依赖

```powershell
# Windows
mvnw.cmd install

# 或直接使用mvn
mvn install
```

### 4.4 启动后端

```powershell
# 方式1：使用Maven
mvn spring-boot:run

# 方式2：打包后运行
mvn package
java -jar target/knowledge-base-1.0.0.jar
```

**预期输出**：
```
Started KnowledgeBaseApplication in X.XXX seconds
```

### 4.5 验证后端

```powershell
# 健康检查
curl http://localhost:8080/api/knowledge

# 预期响应：[]
```

---

## 🌐 五、前端启动

### 5.1 准备前端代码

```powershell
# 进入前端目录
cd D:\QClaw_workspace\ai-knowledge-base\client
```

### 5.2 安装依赖

```powershell
npm install
```

### 5.3 启动前端

```powershell
npm run dev
```

### 5.4 访问界面

```
前端地址：http://localhost:3000
后端API：http://localhost:8080
```

---

## 🔧 六、配置说明

### 6.1 API密钥配置（可选）

编辑 `server/src/main/resources/application.yml`：

```yaml
# 无密钥时使用Mock模式
embedding:
  api:
    key: your-embedding-api-key

llm:
  api:
    key: your-llm-api-key
```

### 6.2 修改端口

| 服务 | 默认端口 | 修改位置 |
|------|----------|----------|
| 后端 | 8080 | application.yml |
| 前端 | 3000 | vite.config.ts |
| 数据库 | 5432 | application.yml |

---

## ✅ 七、验证功能

### 7.1 创建知识库

```powershell
curl -X POST http://localhost:8080/api/knowledge `
  -H "Content-Type: application/json" `
  -d "{\"name\":\"测试知识库\",\"chunkSize\":500}"
```

### 7.2 访问Web界面

打开浏览器访问 http://localhost:3000

### 7.3 测试问答

1. 创建知识库
2. 上传文档（可选，Mock模式也可问答）
3. 进入智能问答页面
4. 发送问题测试

---

## 🛠️ 八、常见问题

### Q1: 端口被占用

```powershell
# 检查端口占用
netstat -ano | findstr "8080 3000"

# 关闭占用进程
taskkill /PID <PID> /F
```

### Q2: 数据库连接失败

```powershell
# 检查PostgreSQL服务
# Windows
Get-Service postgresql*

# 启动服务
net start postgresql-x64-15
```

### Q3: 前端无法连接后端

检查 `vite.config.ts` 代理配置：

```typescript
proxy: {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true
  }
}
```

### Q4: 编译失败

```powershell
# 清理后重新编译
mvn clean package
```

---

## 📦 九、停止服务

```powershell
# 后端：Ctrl+C 停止

# 前端：Ctrl+C 停止

# PostgreSQL（可选）
# Windows服务中停止
net stop postgresql-x64-15
```

---

## 📞 十、技术支持

如有问题，请检查：
1. Java 17+ 是否正确安装
2. Node.js 18+ 是否正确安装
3. PostgreSQL 是否启动
4. 端口是否被占用

---

**文档维护**: 马可行（AI Agent）