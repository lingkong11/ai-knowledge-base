# AI知识库系统 v2.0 - 项目排期计划

> **版本**: v2.0（Phase 1 + Phase 2）  
> **编制**: 马可行（AI Agent）  
> **日期**: 2026-04-08  
> **项目经理**: 马可行（AI Agent）  
> **总工期**: Phase 1: 12天 / Phase 2: 10天 / 共22个工作日

---

## 一、整体开发范围

### 1.1 本期开发目标

```
Phase 1：基础能力补齐（核心：用户认证 + 权限 + 管理后台）
Phase 2：体验优化（核心：流式输出 + 文档预览 + 统计）
```

### 1.2 技术债务清理（立即处理）

| 序号 | 任务 | 工作量 | 优先级 |
|------|------|--------|--------|
| T0.1 | README.md 移除Milvus残留，更新架构图 | 0.5h | 🔴 P0 |
| T0.2 | pom.xml 移除Milvus SDK依赖 | 0.5h | 🔴 P0 |
| T0.3 | docker-compose.yml 移除Milvus/MinIO服务 | 0.5h | 🔴 P0 |
| T0.4 | LOCAL-DEPLOYMENT.md / DEPLOYMENT.md 移除Milvus说明 | 0.5h | 🔴 P0 |

---

## 二、Phase 1 开发计划（12天）

### 2.1 任务分解

#### 第1周：后端核心基础设施

**Day 1-2：用户认证系统**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.1.1 | 设计并创建User实体、UserRepository | 后端 | 1h | User.java, UserRepository.java |
| T1.1.2 | 实现JWT工具类（生成/解析/刷新Token） | 后端 | 2h | JwtUtils.java |
| T1.1.3 | 实现AuthController（register/login/logout/me） | 后端 | 2h | AuthController.java |
| T1.1.4 | 实现AuthService（注册逻辑/登录校验/密码加密） | 后端 | 2h | AuthService.java |
| T1.1.5 | 实现Spring Security配置（JWT Filter/白名单） | 后端 | 2h | SecurityConfig.java, JwtAuthFilter.java |
| T1.1.6 | 编写单元测试（AuthService覆盖率≥80%） | 后端 | 2h | AuthServiceTest.java |

**Day 3-4：权限系统**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.2.1 | 设计Permission实体、Repository | 后端 | 1h | KbPermission.java |
| T1.2.2 | 实现KnowledgeBasePermissionService | 后端 | 3h | KbPermissionService.java |
| T1.2.3 | 所有API增加权限校验（知识库属主/权限验证） | 后端 | 3h | 修改各Controller |
| T1.2.4 | KnowledgeBase表增加ownerId字段，数据迁移 | 后端 | 1h | 修改KnowledgeBase实体 |
| T1.2.5 | 编写权限相关单元测试 | 后端 | 2h | PermissionServiceTest.java |

**Day 5-6：前端认证与用户界面**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.3.1 | 实现Login页面（登录/注册Tab切换） | 前端 | 3h | LoginView.vue |
| T1.3.2 | 实现JWT Token管理（localStorage/Pinia） | 前端 | 2h | user.ts store + axios封装 |
| T1.3.3 | 实现路由守卫（未登录跳转Login） | 前端 | 1h | router/index.ts |
| T1.3.4 | App.vue Header增加用户信息+登出按钮 | 前端 | 1h | App.vue修改 |
| T1.3.5 | 所有API请求自动携带Token | 前端 | 1h | request.ts |

**Day 7：管理后台后端**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.4.1 | 实现AdminController（用户列表/禁用/删除） | 后端 | 2h | AdminController.java |
| T1.4.2 | 实现日志记录（操作审计表+切面） | 后端 | 2h | OperationLog.java, LogAspect |
| T1.4.3 | 实现AdminService（用户管理/知识库管理） | 后端 | 2h | AdminService.java |
| T1.4.4 | 管理端API单元测试 | 后端 | 2h | AdminServiceTest.java |

#### 第2周：管理后台前端 + 集成测试

**Day 8-9：管理后台前端**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.5.1 | 实现AdminLayout（管理端布局+侧边栏） | 前端 | 2h | AdminLayout.vue |
| T1.5.2 | 实现AdminLogin页面 | 前端 | 1h | AdminLoginView.vue |
| T1.5.3 | 实现用户管理页面（列表/禁用/启用） | 前端 | 3h | UserManagementView.vue |
| T1.5.4 | 实现知识库管理页面（全部知识库统计） | 前端 | 2h | AdminKnowledgeView.vue |
| T1.5.5 | 实现操作日志页面 | 前端 | 2h | OperationLogView.vue |

**Day 10-11：权限UI + 知识库分类**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.6.1 | 知识库管理页面增加权限管理入口 | 前端 | 1h | KnowledgeList.vue修改 |
| T1.6.2 | 实现权限管理对话框（添加/移除/修改权限） | 前端 | 3h | PermissionDialog.vue |
| T1.7.1 | 实现分类CRUD（Category实体+API+前端） | 前后端 | 3h | Category相关 |
| T1.7.2 | 知识库增加标签字段（多选tag） | 前后端 | 3h | Tag字段修改 |

**Day 12：集成测试 + 修复**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T1.8.1 | 后端集成测试（Postman或JUnit） | 后端 | 3h | Integration test suite |
| T1.8.2 | 前端E2E测试（Playwright） | 前端 | 3h | E2E test cases |
| T1.8.3 | Bug修复 | 全员 | 3h | - |
| T1.8.4 | Phase 1 测试报告 | 全员 | 1h | TEST-REPORT-PHASE1.md |

### 2.2 Phase 1 甘特图

```
Week 1 (Day 1-7)                    Day
任务                              1  2  3  4  5  6  7
─────────────────────────────────────────────────────
T0 技术债务清理                   ██                   
                                  
用户认证系统                      ████████              
T1.1.1 User实体                   █                      
T1.1.2 JWT工具类                       █                  
T1.1.3 AuthController                 █                  
T1.1.4 AuthService                       █               
T1.1.5 Spring Security                   █              
T1.1.6 单元测试                            █            
                                  
权限系统                            ████████             
T1.2.1 Permission实体                    █               
T1.2.2 KbPermissionService                    █           
T1.2.3 API权限校验                           █          
T1.2.4 ownerId迁移                            █         
T1.2.5 权限测试                                 █        
                                  
前端认证+UI                          ████████              
T1.3.1 Login页面                            █           
T1.3.2 Token管理                              █          
T1.3.3 路由守卫                                 █         
T1.3.4 Header用户信息                            █        
T1.3.5 API自动携带Token                           █       
                                  
Week 2 (Day 8-12)                  Day
任务                              8  9  10 11 12
─────────────────────────────────────────────────────
管理后台后端                          ██████               
T1.4 AdminController                    █                  
T1.4.2 日志审计                            █                
T1.4.3 AdminService                          █              
T1.4.4 后端测试                                  █            
                                  
管理后台前端                            ████████            
T1.5 AdminLayout                              █              
T1.5.2 AdminLogin                                 █            
T1.5.3 用户管理页面                               █            
T1.5.4 知识库管理页面                                  █           
T1.5.5 操作日志页面                                    █           
                                  
权限UI+分类                               ████████              
T1.6 权限管理UI                                   █              
T1.7 知识库分类                                      █             
                                                          
集成测试                                    ██████              
T1.8.1 后端集成测试                                    █            
T1.8.2 前端E2E测试                                       █           
T1.8.3 Bug修复                                             █         
T1.8.4 Phase1测试报告                                       █        
```

---

## 三、Phase 2 开发计划（10天）

### 3.1 任务分解

**Day 13-14：流式输出（SSE）**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.1.1 | 后端实现SSE端点（/api/chat/stream-query） | 后端 | 3h | RAGController流式方法 |
| T2.1.2 | 后端LLM调用改为流式响应 | 后端 | 2h | 修改RAGService |
| T2.1.3 | 前端实现EventSource接收流式数据 | 前端 | 3h | ChatView流式逻辑 |
| T2.1.4 | 前端打字机效果渲染 | 前端 | 1h | Markdown逐字追加 |
| T2.1.5 | 前端「停止生成」按钮 | 前端 | 1h | AbortController |

**Day 15-16：文档在线预览**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.2.1 | 引入pdf.js依赖 | 前端 | 0.5h | package.json |
| T2.2.2 | 实现DocumentPreviewDrawer组件（PDF渲染） | 前端 | 4h | DocumentPreview.vue |
| T2.2.3 | 实现Markdown/Text预览（不用PDF.js） | 前端 | 1h | 复用marked |
| T2.2.4 | 后端增加文档原始内容获取接口 | 后端 | 1.5h | GET /api/documents/{id}/content |
| T2.2.5 | Word/Excel转PDF后端服务（可选，暂跳过） | 后端 | - | 延期v2.1 |

**Day 17-18：问答统计**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.3.1 | 设计统计表（qa_statistics, document_stats） | 后端 | 1h | 实体类 |
| T2.3.2 | 实现统计API（问题量/文档热度/未解答问题） | 后端 | 3h | StatsController.java |
| T2.3.3 | 实现统计页面UI（ECharts图表） | 前端 | 3h | KnowledgeStatsView.vue |
| T2.3.4 | 高频问题Top5/热门文档Top5组件 | 前端 | 2h | TopLists组件 |
| T2.3.5 | 问答接口记录统计日志 | 后端 | 1h | RAGService增加统计记录 |

**Day 19：会话导出 + 知识溯源**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.4.1 | 会话导出API（Markdown格式） | 后端 | 2h | ExportController.java |
| T2.4.2 | 前端导出按钮+下载 | 前端 | 1h | ChatView增加导出按钮 |
| T2.5.1 | 知识溯源UI（每句话标注来源） | 前端 | 3h | 消息气泡内嵌来源标注 |
| T2.5.2 | 后端返回细粒度来源（每个chunk的位置） | 后端 | 2h | 修改RAGService返回格式 |

**Day 20：文档管理优化 + 收尾**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.6.1 | 文档列表增加文件大小/状态图标 | 前端 | 1h | DocumentList.vue优化 |
| T2.6.2 | 文档批量操作（批量上传/批量删除） | 前端 | 2h | 批量操作栏 |
| T2.6.3 | 切片预览页面优化（可点击跳转到文档） | 前端 | 1h | ChunkPreview组件 |

**Day 21-22：集成测试 + 文档 + 交付**

| 序号 | 任务 | 负责人 | 工时 | 交付物 |
|------|------|--------|------|--------|
| T2.7.1 | 后端集成测试（覆盖率≥80%） | 后端 | 3h | Test suite |
| T2.7.2 | 前端E2E测试 | 前端 | 3h | Playwright cases |
| T2.7.3 | 更新README（v2.0新功能说明） | 全员 | 1h | README.md |
| T2.7.4 | 更新所有文档 | 全员 | 2h | 各类文档同步 |
| T2.7.5 | Bug修复 | 全员 | 2h | - |
| T2.7.6 | Phase 2 + 整体测试报告 | 全员 | 1h | TEST-REPORT-v2.0.md |

### 3.2 Phase 2 甘特图

```
任务                        Day
                          13 14 15 16 17 18 19 20 21 22
──────────────────────────────────────────────────────
流式输出SSE                ██████                      
T2.1.1 SSE后端                █                         
T2.1.2 LLM流式响应              █                        
T2.1.3 EventSource前端            █                       
T2.1.4 打字机效果                   █                     
T2.1.5 停止生成                        █                 
                                      
文档在线预览                      ██████████               
T2.2.1 pdf.js依赖                       █               
T2.2.2 PDF渲染Drawer                         █           
T2.2.3 MD/Text预览                           █           
T2.2.4 后端内容接口                             █           
                                      
问答统计                               ██████████             
T2.3.1 统计表设计                            █             
T2.3.2 统计API                                  █         
T2.3.3 ECharts图表                                █        
T2.3.4 TopLists组件                                █       
T2.3.5 统计记录                                      █       
                                      
会话导出+溯源                               ████████              
T2.4 导出                                      █            
T2.5 知识溯源                                     █          
                                      
文档管理优化                                  ████████            
T2.6.1 列表优化                                     █          
T2.6.2 批量操作                                       █         
T2.6.3 切片预览                                        █        
                                      
集成测试+文档                                      ████████████    
T2.7.1 后端集成测试                                       █         
T2.7.2 前端E2E                                             █        
T2.7.3 更新README                                             █       
T2.7.4 文档同步                                                █      
T2.7.5 Bug修复                                                    █     
T2.7.6 测试报告                                                      █    
```

---

## 四、团队分工

### 4.1 人员配置

| 角色 | 负责模块 |
|------|----------|
| **后端工程师（马可行）** | Spring Boot API、JWT认证、权限系统、SSE流式、数据库 |
| **前端工程师（马可行）** | Vue 3 UI、Element Plus、管理后台、ECharts、Playwright |

### 4.2 并行工作策略

```
✅ 可完全并行：
- 后端：用户认证 + 前端：登录页面
- 后端：管理后台 + 前端：管理后台
- 后端：统计API + 前端：统计页面

⚠️ 有依赖关系：
- 后端JWT完成前 → 前端Token管理无法开发
- User实体完成后 → 权限系统才可开始
- SSE后端完成后 → 前端流式逻辑才可开发
```

---

## 五、里程碑

| 里程碑 | 日期 | 交付内容 |
|--------|------|----------|
| **M0 清理完成** | Day 1 上午 | 4个技术债务清理，代码与文档一致 |
| **M1 认证可用** | Day 3 | 用户可注册/登录，后端API认证通过 |
| **M2 权限就绪** | Day 6 | 知识库权限体系完整，API全部鉴权 |
| **M3 管理后台** | Day 11 | Admin页面可投入使用 |
| **M4 Phase 1 完成** | Day 12 | 完整集成测试通过，Phase 1交付 |
| **M5 流式+预览** | Day 16 | 核心体验功能上线 |
| **M6 统计上线** | Day 18 | 问答统计页面可查看 |
| **M7 v2.0 正式交付** | Day 22 | 完整测试通过，文档齐全，Git Tag v2.0.0 |

---

## 六、交付物清单

### 6.1 代码交付物

| 类型 | 文件/模块 | 说明 |
|------|-----------|------|
| **后端新增** | User.java, UserRepository | 用户实体 |
| | AuthController, AuthService | 认证模块 |
| | JwtUtils, JwtAuthFilter, SecurityConfig | JWT认证基础设施 |
| | KbPermission.java, KbPermissionService | 权限模块 |
| | AdminController, AdminService | 管理后台API |
| | OperationLog.java, LogAspect | 操作审计 |
| | KbCategory.java | 分类模块 |
| | StreamQueryController | SSE流式问答 |
| | StatsController | 统计API |
| | ExportController | 会话导出 |
| **前端新增** | views/LoginView.vue | 登录页 |
| | views/admin/*.vue | 管理后台4个页面 |
| | components/PermissionDialog.vue | 权限管理 |
| | components/DocumentPreview.vue | 文档预览 |
| | components/KnowledgeStats.vue | 统计图表 |
| | stores/user.ts | 用户状态管理 |

### 6.2 文档交付物

| 文档 | 说明 | 更新频率 |
|------|------|----------|
| README.md | 项目说明（含v2.0新功能） | 最终交付时 |
| PRD-2026-v2.0.md | 完整需求文档 | ✅本期新增 |
| UI-DESIGN-v2.0.md | UI设计规范 | ✅本期新增 |
| PROJECT-PLAN-v2.0.md | 本排期计划 | ✅本期新增 |
| TEST-REPORT-PHASE1.md | Phase 1测试报告 | Day 12 |
| TEST-REPORT-v2.0.md | v2.0完整测试报告 | Day 22 |
| OPERATION-MANUAL-v2.0.md | 操作手册v2 | 最终交付时 |
| CHANGELOG.md | 版本变更日志 | 最终交付时 |

---

## 七、风险评估

| 风险 | 等级 | 应对措施 |
|------|------|----------|
| SSE流式LLM接口兼容性 | 🟠 中 | 先实现非流式版本作为降级方案 |
| PDF.js大文件性能 | 🟠 中 | 限制预览文件大小（≤20MB），大文件提示下载 |
| JWT Token刷新逻辑复杂 | 🟡 低 | 简化方案：AccessToken有效期2h，Refresh 7d |
| ECharts图表开发耗时 | 🟡 低 | 使用Element Plus内置图表或简化版统计 |
| 两周内无法完成 | 🟡 低 | Phase 1砍掉分类功能（延期至Phase 2） |

---

## 八、Git提交规范

```bash
# 提交格式：type(scope): description
# type: feat | fix | refactor | docs | test | chore

# 示例：
git commit -m "feat(auth): implement JWT authentication system"
git commit -m "feat(permission): add RBAC for knowledge base access"
git commit -m "fix(docs): remove Milvus references from README"
git commit -m "docs(prd): add v2.0 product requirements document"
git commit -m "test: add unit tests for AuthService"

# Git Tag：
git tag -a v2.0.0-phase1 -m "Phase 1: Auth + Permission + Admin"
git tag -a v2.0.0 -m "v2.0.0: Full feature release"
```

---

**排期计划编制**: 马可行（AI Agent）  
**下次更新**: Phase 1 完成后（Day 13）  
**计划评审**: 请马可确认后启动开发
