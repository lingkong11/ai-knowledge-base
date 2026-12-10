# 证据汇总 — KB-AI-007

> 由各卡执行报告汇总，不重写细节。用于 G4 审阅与交付留档。

- 日期：2026-12-10
- 变更：KB-AI-007（Day12：HITL 审批边界与 nextNode/withResume 接线）
- 分支：feat/KB-AI-007（已本地 `--no-ff` 合并回 dev；基线 dev @ 99395c6）
- 范围：agent 审批判定 + pause 落盘 + 批准/拒绝续跑 + Graph 恢复配置 + REST 端点
- G4 tree：644e8bb248c5c521dd3b4cf3590e6bdcb46f38a8
- 环境指纹：JDK 17.0.10 / Maven 3.9.6 / Docker 29.9.3（daemon 未运行）/ Windows；本地仓库 E:\repo
- 复用来源：KB-AI-005 的 checkpoint 落盘链路（AgentCheckpoint / AgentRunState / CheckpointPort / GraphCheckpointAdapter）；KB-AI-004 的 ToolPort / ReActUseCase / TripleBrake；guide/week3-delivery/K13 的 HITL 边界原则

## 1. 交付范围

| # | 需求 | 实现 |
|---|---|---|
| 1 | 读自治、写审批 | domain `ApprovalDecision` / `ApprovalPolicy` / `WriteToolApprovalPolicy`（写工具名单 `leave_apply`）；未知工具默认 ALLOW，不阻断读类扩展 |
| 2 | pause 落盘 | `AgentSessionUseCase.call` 遇 REVIEW 不执行工具、不消耗预算，构造 `PendingApproval` 附到 `AgentRunState.nextNode="approval:pending"`；`GraphCheckpointAdapter` 把 `kb.agent.pendingApproval` 写入 state map 并可宽松还原 |
| 3 | 批准/拒绝续跑 | `ApprovalUseCase.approve/reject`：load pending → 批准经 `ReActUseCase.call` 续跑原工具 / 拒绝不执行 → 清空 pending、`nextNode="agent"`、新 UUID 落盘；`BrakeReason` 扩 `PAUSED`/`REJECTED` |
| 4 | nextNode/withResume 接线 | infrastructure `GraphResumeConfigFactory` 用 Graph Core 真实 `RunnableConfig.Builder.nextNode/resume/addHumanFeedback` + `InterruptionMetadata.ToolFeedback` 产出 pause/approve/reject 配置对象，测试断言 `nextNode` / `HUMAN_FEEDBACK` metadata / `FeedbackResult` |
| 5 | REST 端点 | `POST /api/agent/call`（写工具返回 PAUSED）、`GET /api/agent/pending/{threadId}`（404 无 pending）、`POST /api/agent/approve`（approve/reject，404 无 pending，400 非法 action）；`/api/agent/**` 已放行 |

## 2. G4 门禁结果

| 项 | 命令 | tree | 结果 |
|---|---|---|---|
| 全量测试 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo test` | 644e8bb... | exit 0，40 测试类 / 129 测试全绿，Skipped 0 |
| 覆盖率 | 本 change 新增 5 测试类 21 测试（ApprovalPolicyTest 4 / AgentSessionPauseTest 3 / ApprovalUseCaseTest 5 / GraphResumeConfigFactoryTest 4 / AgentApprovalControllerTest 5） | 644e8bb... | JaCoCo 未配置（沿用既有约定）；每个行为分支有断言 |
| T1 定向 | `mvn ... -Dtest='ApprovalPolicyTest,AgentSessionPauseTest' test` | 67a3d8c | 红灯 exit 1（缺 domain 类型）→ 绿灯 exit 0 + 影响面全量 exit 0 |
| T2 定向 | `mvn ... -Dtest='ApprovalUseCaseTest,GraphResumeConfigFactoryTest,AgentApprovalControllerTest' test` | 137c3f3 | 红灯 exit 1（缺用例类/工厂）→ 绿灯 exit 0 + 全量 exit 0 |
| 静态分析 | `grep -rn 'import org.springframework\|com.alibaba\|jakarta\|com.fasterxml' .../agent/domain/` | 644e8bb... | 零命中，agent domain 层 JDK-only |
| Lint | `dev_loop_lint.py --root . --staged` + `--dupes` | 644e8bb... | 0 block，0 warn；卡表流程改为指向 skill 主文档，避免跨 change 重复 |
| 契约对齐 | `AgentController` 四端点 + `SecurityConfig` 放行 + `api-verify.md` javap 签名对照 contract §5/§6 | 644e8bb... | nextNode/resume/addHumanFeedback 签名实证一致；`HUMAN_FEEDBACK_METADATA_KEY="HUMAN_FEEDBACK"` 已核验 |
| 构建 | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package` | 644e8bb... | exit 0，bootJar 230 MB |

## 3. 构建与交付

```text
产物     : server/target/knowledge-base-1.0.0.jar（bootJar）
API      : POST /api/agent/call、GET /api/agent/checkpoint/{threadId}、GET /api/agent/pending/{threadId}、POST /api/agent/approve（新增后两个）
HEALTH   : 全量测试中 ApplicationContextStartupTest 断言 /api/health 返回 UP（exit 0）
SIZE     : 230 MB（bootJar，含 AI 依赖）
签名     : 无（本地开发包）
构建时间 : 2026-12-10
构建命令 : mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -DskipTests package
```

**HITL 实测**（领域纯测试 + Graph Core 真实对象 + MockMvc）：
- 写工具 `leave_apply` → `PAUSED`，工具 `execute` 未调用，`nextNode="approval:pending"`，pending 随 checkpoint 落盘。
- 批准 → 原工具执行 1 次、结果回填、pending 清空、`nextNode="agent"`；拒绝 → 工具 0 次执行、`REJECTED` 原因、pending 清空。
- `GraphResumeConfigFactory` 用真实 `RunnableConfig` 断言：`nextNode()="approval"`、`HUMAN_FEEDBACK` metadata 为 `InterruptionMetadata`、反馈结果 `APPROVED`/`REJECTED`、拒绝原因落到 `ToolFeedback.getResponse()`。
- REST 层：写工具 call → pending 可得 → approve/reject → pending 404；非法 action 400。

## 4. 未覆盖与风险

- 真实 ReactAgent 实例与 `CompiledGraph.invoke` 的 pause→resume 端到端未执行：无模型 key、无真实 Graph 续跑。`GraphResumeConfigFactory` 只构造 `RunnableConfig` 对象证明 nextNode/withResume 接线，不触发图执行。
- 框架原生 `ToolPermissionPolicy.Decision.REVIEW` / `HumanInTheLoopHook` 未接线（api-verify.md 记录 javap 签名）；本 change 用领域 `ApprovalPolicy` 实现同一"读自治/写审批"语义，接真实 Agent 时可替换为框架策略。
- 真实 `PostgresSaver` 端到端仍未跑（无 PG daemon，沿用 KB-AI-005 未覆盖项）；HITL 测试用 `MemorySaver`/FakeCheckpointPort。
- 审批"编辑后批准"（FeedbackResult.EDITED）未实现，本 change 只做 approve/reject 两态，符合 Day12 验收。
- Day11 端到端主流程、Day13–14 演示脚本、前端 `client/` 页面属范围外（KB-AI-007 T1/T3 与 D5）。
- 行覆盖率数值未量化（JaCoCo 未配置，沿用既有约定）；新增 5 测试类、21 测试。
- G5 发布需用户明确确认，AI 不执行生产发布；未 push、未打 tag。

## 5. 提交

- 规格 `275b8b1` `docs(KB-AI-007): HITL 规格、契约冻结与卡表`
- 契约澄清 `f3c4f5b` `docs(KB-AI-007): 澄清审批结果码复用 BrakeReason`
- T1 `67a3d8c` `feat(KB-AI-007): T1 审批判定与写工具 pause 落盘`
- T2 `137c3f3` `feat(KB-AI-007): T2 批准/拒绝续跑与 nextNode/resume 接线`
- 合并 `b110d61`（tree `644e8bb248c5c521dd3b4cf3590e6bdcb46f38a8`）

## 6. 回滚

- 保留分支：feat/KB-AI-007
- 回滚命令：`git revert -m 1 b110d61`
