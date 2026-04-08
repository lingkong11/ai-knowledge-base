# AI知识库系统 - 本地原生启动文档

> 不使用 Docker，直接在本地运行所有服务（推荐方式）

**文档版本**: 2.0（v2.0 更新）  
**更新时间**: 2026-04-08

---

## 一、环境要求

### 1.1 基础软件

| 软件 | 版本 | 说明 |
|------|------|------|
| JDK | 17+ | [下载地址](https://adoptium.net/) |
| Node.js | 18+ | [下载地址](https://nodejs.org/) |
| npm | 9+ | 随 Node.js 一起安装 |
| PostgreSQL | 15+ | [下载地址](https://www.postgresql.org/) |

### 1.2 环境检查

```powershell
# 检查 Java 版本
java -version

# 检查 Node 版本
node -v

# 检查 npm 版本
npm -v

# 检查 PostgreSQL
psql --version
```

---

## 二、数据库准备

### 2.1 安装 PostgreSQL

**Windows**：下载安装包 [PostgreSQL 15](https://www.postgresql.org/download/windows/)，安装时设置端口 5432。

**macOS**：
```bash
brew install postgresql@15
brew services start postgresql@15
```

### 2.2 配置 pg_hba.conf（空密码认证）

编辑 `pg_hba.conf`（PostgreSQL 数据目录中），确保有这条配置：

```
# 本地连接使用 trust 认证（无需密码）
local   all             all                                     trust
host    all             all             127.0.0.1/32            trust
host    all             all             ::1/128                 trust
```

修改后重启 PostgreSQL：
```bash
# Windows：重启服务
net stop postgresql-x64-15
net start postgresql-x64-15

# macOS
brew services restart postgresql@15
```

### 2.3 创建数据库

```sql
psql -U postgres

-- 创建数据库
CREATE DATABASE knowledge_base;

\q
```

---

## 三、后端启动

### 3.1 配置 JDK 17（重要！）

系统需使用 JDK 17，Maven 3.9+ 才能正确编译。

```powershell
# 设置 JAVA_HOME（指向 JDK 17）
$env:JAVA_HOME = 'D:\Install\jdk-17.0.2'

# 验证
$env:JAVA_HOME = 'D:\Install\jdk-17.0.2'; & "$env:JAVA_HOME\bin\java.exe" -version
```

### 3.2 编译并启动

```powershell
cd D:\QClaw_workspace\code\ai-knowledge-base\server

# 编译（首次约3分钟，后续增量编译约10秒）
$env:JAVA_HOME = 'D:\Install\jdk-17.0.2'; mvn spring-boot:run
```

**预期输出**：
```
Started KnowledgeBaseApplication in X.XXX seconds
```

### 3.3 验证后端

```powershell
curl http://localhost:8080/api/health
# 预期响应：{"code":0,"data":{"status":"UP","service":"ai-knowledge-base"...}}
```

### 3.4 配置 API 密钥（可选）

编辑 `src/main/resources/application.yml`，或使用环境变量：

```powershell
# Windows PowerShell
$env:LLM_API_KEY = "your-deepseek-key"
$env:EMBEDDING_API_KEY = "your-embedding-key"
$env:JWT_SECRET = "your-production-secret-key-min-32-chars"
```

---

## 四、前端启动

```powershell
cd D:\QClaw_workspace\code\ai-knowledge-base\client

npm install
npm run dev
```

**访问地址**：
- 前端界面：http://localhost:3000
- 后端API：http://localhost:8080

---

## 五、常见问题

### Q1: Maven 编译失败（--release 版本错误）

**原因**：系统 Maven 默认使用 JDK 8，与项目的 Java 17 不兼容。

**解决**：设置 JAVA_HOME 环境变量后重新编译：
```powershell
$env:JAVA_HOME = 'D:\Install\jdk-17.0.2'; mvn compile
```

### Q2: 数据库连接失败（password authentication failed）

**原因**：PostgreSQL 未配置 trust 认证。

**解决**：修改 `pg_hba.conf` 添加 trust 规则（见 2.2 节），然后重启 PostgreSQL。

### Q3: 端口被占用

```powershell
netstat -ano | findstr "8080 3000 5432"
taskkill /PID <PID> /F
```

### Q4: 前端无法连接后端

检查 Vite 代理配置（`vite.config.ts`）已正确设置 `/api` → `http://localhost:8080`。

---

## 六、快速验证

### 6.1 用户注册（无需启动前端）

```bash
curl -X POST http://localhost:8080/api/auth/register ^
  -H "Content-Type: application/json" ^
  -d "{\"username\":\"test\",\"password\":\"test123\",\"email\":\"test@example.com\"}"
```

### 6.2 用户登录

```bash
curl -X POST http://localhost:8080/api/auth/login ^
  -H "Content-Type: application/json" ^
  -d "{\"username\":\"test\",\"password\":\"test123\"}"
```

### 6.3 使用 Token 访问受保护接口

```bash
curl http://localhost:8080/api/knowledge ^
  -H "Authorization: Bearer <accessToken>"
```

---

## 七、停止服务

```powershell
# 后端：Ctrl+C 停止

# 前端：Ctrl+C 停止

# PostgreSQL（可选）
net stop postgresql-x64-15
```

---

**文档维护**: 马可行（AI Agent）
