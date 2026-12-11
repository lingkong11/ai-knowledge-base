# 证据汇总 — KB-AI-015

> 由各卡执行报告与 G4 验证记录汇总。正式归档证据，合并已完成。

- 日期：2026-12-11
- 变更：KB-AI-015
- 分支：dev（合并自 feat/KB-AI-015）
- 范围：真实用户注册/登录、租户隔离、知识库创建、文档上传→切分→向量化→入库、前端接线
- G4 tree：d3621459ec6fbc9dbff6a950b22d79a91b6f7d0a
- 环境指纹：Windows win32 / Bash；JDK 17（D:/Install/JDK17）；Node v22.23.4；Spring Boot 4.2.0 + Spring AI Alibaba 2.1.0.1；Maven repo E:/repo；JaCoCo 0.8.13
- 复用来源：无

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | 真实用户注册与登录 | `POST /api/auth/register` 开独立租户 + ADMIN + BCrypt + 自动签 JWT；登录兼容原种子用户 |
| 2 | 文档数据租户隔离 | 新端点 tenantId 只取 principal；store 查询带 `WHERE tenant_id`；跨租户返回 404 |
| 3 | 真实创建知识库 | `POST/GET /api/knowledge-bases` + 前端列表/新建 |
| 4 | 上传→解析→切分→向量化→入库 | multipart 上传、Tika `parse(byte[])`、分块、Embedding、pgvector 落库、状态/切片数可见 |
| 5 | 前端闭环 | 登录/注册页、路由守卫、Bearer 注入、知识库页、文档上传/列表页 |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | a79aec66 | exit 0；244 测试，failures 0 / errors 0 / skipped 0 |
| 覆盖率 | 同上（JaCoCo report） | a79aec66 | Server 模块行覆盖率 1737/1928 = 90.1%，达仓库级门槛 |
| 静态分析 | `grep -R Spring/SDK imports knowledge/domain identity/domain` | a79aec66 | 零命中，domain 保持 JDK-only |
| Lint | `dev_loop_lint.py --root E:/workspace/ai-knowledge-base --dupes` | a79aec66 | exit 0，零 block |
| 前端测试 | `cd client && npm test` | 33b5a15 | exit 0；27 测试全绿 |
| 前端类型检查/构建 | `npx vue-tsc --noEmit` + `npx vite build` | 33b5a15 | 均 exit 0 |
| 后端打包 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package` | 2c272b1a | exit 0 |
| dev 冒烟 | `mvn ... -Dtest=RegisterUseCaseTest,AuthControllerRegisterTest,KnowledgeBaseControllerTest,DocumentControllerTest test` + 前端 npm test/vue-tsc/vite build | d3621459 | 均 exit 0 |

- 每卡红灯→实现→绿灯，以及补测 16 例将覆盖率从 87.3% 提升到 90.1%，详见 `g4-findings.md`。

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar
API      : /api/auth/register, /api/auth/login, /api/knowledge-bases(/\{id\}), /api/knowledge-bases/\{kbId\}/documents
HEALTH   : GET /api/health（未在本 change 修改）
SIZE     : 230M
SHA256   : b3bd36509e337ea12653aa86aa7d60f1494590ecaac5b12f2f3f6f4a2b296667
签名     : 未签名（本地交付）
构建时间 : 2026-12-11 10:37+08:00
构建命令 : mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package
```

## 4. 未覆盖与风险

- 真实 pgvector 端到端（HNSW / `<=>`）未跑：无 PG daemon；H2 无法承载 vector 列，DocumentChunkStore 在集成测试中 mock。
- 真实 DashScope Embedding / Rerank 未调用：无 key，默认 mock provider（1024 维）。
- 文件解析字节测试只覆盖文本/MD，未放真实 PDF/DOCX 二进制样本。
- MinIO 未接线（G1 选本地磁盘）；异步入库与进度轮询未做（G1 选同步）。
- 真实浏览器联调/截图未做；UI 验收靠 vue-tsc + vite build + 27 例纯逻辑测试。
- 部分子包覆盖率仍低于 90%（离线 CLI / 外部 SDK 适配与前序存量），按 App/Server/Web 仓库级口径已达标，子包补测另列批次。
- 未 push、未打 tag、未部署；dev 领先 origin/dev 10 个提交。

## 5. 提交

- 规格冻结 `874a247`
- T1 `f0ce8ca`
- T2 `6143c04`
- T3 `6612928`
- T4 `33b5a15`
- JaCoCo `16a7dce`
- 补测 `4134cf0`
- 合并 `06fcebc`（tree `d3621459ec6fbc9dbff6a950b22d79a91b6f7d0a`）

## 6. 回滚

- 保留分支：feat/KB-AI-015
- 回滚命令：`git revert -m 1 06fcebc`
- additive schema：`document.chunk_count`；上传目录 `./uploads` 已 gitignore，不随回滚删除用户文件。
