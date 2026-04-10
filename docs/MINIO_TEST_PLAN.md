# MinIO 集成测试计划

## 测试环境
- MinIO 地址: http://localhost:9000
- Console: http://localhost:9001
- Bucket: knowledge-base
- 用户名: minioadmin / minioadmin123

## 测试步骤

### 1. 启动 MinIO
`powershell
.\scripts\start-minio.ps1
`

### 2. 启动后端
`powershell
cd server
D:\Install\jdk8="C:\Program Files\Java\jdk-17"
="http://localhost:9000"
mvn spring-boot:run
`

### 3. 测试功能

#### 3.1 文档上传
- 登录系统
- 进入知识库
- 上传 PDF/Word/TXT 文件
- 验证 MinIO Console 中能看到对象

#### 3.2 文档预览
- 点击已上传文档的预览按钮
- 验证 PDF/图片能正常显示
- 验证 TXT/Markdown 能正常渲染

#### 3.3 文档下载
- 点击下载按钮
- 验证文件内容完整

#### 3.4 文档删除
- 删除文档
- 验证 MinIO 中对象已删除

## 预期结果
- 所有操作通过 MinIO 完成，不依赖本地文件系统
- 文件存储在 minio-data 目录
- 数据库 ile_path 字段存储对象名称（如 documents/uuid_filename.pdf）
