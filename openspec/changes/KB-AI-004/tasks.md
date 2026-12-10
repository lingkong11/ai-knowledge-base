# KB-AI-004 卡表

| 卡 | 目标 | 范围文件 | 测试先行证据 | 验证命令 | DoD |
|---|---|---|---|---|---|
| **T0** Rerank 对比 | 前后 Hit Rate 可复跑对比 | `evaluation/{domain,application,infrastructure,interfaces}`、`.env.example`、`application.yml` | `OfflineRerankAdapterTest`（只重排不增删）、`RerankComparisonTest`（前后数值 + 可复跑）、`RerankEvalControllerTest`（端点） | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='OfflineRerankAdapterTest,RerankComparisonTest,RerankEvalControllerTest' test` | 同 version 报告相等；Mock 不依赖网络；模型配置落地 |
| **T1** Tool Calling | 两工具 + 前置校验 + 回填 | `agent/{domain,application,infrastructure/interfaces}` | `ToolValidationTest`（非法参数零执行）、`ToolCallUseCaseTest`（读写各一 + 回填） | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='ToolValidationTest,ToolCallUseCaseTest' test` | execute 未被非法调用；结果回填；白名单拒绝未注册工具 |
| **T2** 三重刹车 | 轮次 / Token / argsHash 熔断 | `agent/{domain,application,infrastructure}` | `BudgetGuardTest`、`ToolCallKeyTest`、`TripleBrakeTest` | `mvn -f server/pom.xml -q -Dmaven.repo.local=E:/repo -Dtest='BudgetGuardTest,ToolCallKeyTest,TripleBrakeTest' test` | 三刹车各有用例；domain JDK-only；原因码可观察 |
| **G4** 收口 | 全量绿 + 证据 + 合并 | `evidence.md`、`api-verify.md` | 全量 `mvn test` + `package`、`docker compose config -q`、lint（staged + `--dupes`）、domain import 检查、契约对齐 | 同上 | 覆盖率与 lint 达标；本地 `--no-ff` 合并回 dev；不 push |

每卡固定流程：测试先行（先跑红灯）→ 实现 → 定向测试 → 全量测试 → analyze → lint 零 block → commit `feat(KB-AI-004): T<n> …` → 卡转 `in_review`。
