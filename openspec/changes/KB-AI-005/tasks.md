# KB-AI-005 卡表

| 卡 | 目标 | 范围文件 | 测试先行证据 | 验证命令 | DoD |
|---|---|---|---|---|---|
| **T1** Checkpoint 落盘 | domain 快照 + Graph saver 写入/读取/历史 + 生产配置 | `agent/{domain,application,infrastructure}`、`application.yml`、`.env.example`、`ApplicationContextStartupTest` | `GraphCheckpointAdapterTest`（MemorySaver + H2Saver 写入/读取/历史）、`CheckpointConfigTest`（生产参数、provider 分支） | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='GraphCheckpointAdapterTest,CheckpointConfigTest' test` | saver 状态往返等价；生产配置不删表；domain JDK-only |
| **T2** threadId 重启恢复 | 三重刹车回填 + session 续跑 + REST 端点 | `agent/{domain,application,interfaces}`、`SecurityConfig` | `TripleBrakeRestoreTest`、`AgentSessionUseCaseTest`、`AgentControllerTest` | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='TripleBrakeRestoreTest,AgentSessionUseCaseTest,AgentControllerTest' test` | 跨实例恢复步数/token/去重；未知 threadId 从零；端点可查 |
| **G4** 收口 | 全量绿 + 证据 + 合并 | `evidence.md`、`api-verify.md` | 全量 `mvn test` + `package`、lint（staged + `--dupes`）、domain import 检查、契约对齐 | 全量理由: change 收口必须验证跨模块影响面 | 契约对齐；本地 `--no-ff` 合并回 dev；不 push |

每卡固定流程：沿用 develop-loop 标准内环（测试先行 → 实现 → 定向 → 全量 → analyze → lint → commit → 转 `in_review`），细节见 `openspec/changes/KB-AI-004/tasks.md`。本 change 的 commit 前缀为 `feat(KB-AI-005): T<n> …`。
