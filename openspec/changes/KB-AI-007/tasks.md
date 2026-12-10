# KB-AI-007 卡表

| 卡 | 目标 | 范围文件 | 测试先行证据 | 验证命令 | DoD |
|---|---|---|---|---|---|
| **T1** 审批判定与 pause | domain 审批类型 + 读写工具判定 + pause 落盘 | `agent/{domain,application,infrastructure}` | `ApprovalPolicyTest`（读写判定）、`AgentSessionPauseTest`（写工具不执行 + nextNode 标记 + checkpoint 落盘） | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='ApprovalPolicyTest,AgentSessionPauseTest' test` | 读自治/写审批；pause 无副作用；domain JDK-only |
| **T2** 批准/拒绝与 resume | 审批用例 + Graph 恢复配置 + REST 端点 | `agent/{application,infrastructure,interfaces}`、`SecurityConfig` | `ApprovalUseCaseTest`（批准续跑/拒绝无副作用/无 pending 抛错）、`GraphResumeConfigFactoryTest`（nextNode/resume/humanFeedback 真实对象）、`AgentApprovalControllerTest`（端点 + 404 + 400） | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='ApprovalUseCaseTest,GraphResumeConfigFactoryTest,AgentApprovalControllerTest' test` | 批准执行/拒绝不执行；RunnableConfig 真实断言；契约对齐 |
| **G4** 收口 | 全量绿 + 证据 + 合并 | `evidence.md`、`api-verify.md` | 全量 `mvn test` + `package`、lint（staged + `--dupes`）、domain import 检查、契约对齐 | 全量理由: change 收口必须验证跨模块影响面 | 契约对齐；本地 `--no-ff` 合并回 dev；不 push |

每卡固定流程：沿用 develop-loop skill 主文档 §4 内环定义（不在此复述），本 change 的 commit 前缀为 `feat(KB-AI-007): T<n> …`。
