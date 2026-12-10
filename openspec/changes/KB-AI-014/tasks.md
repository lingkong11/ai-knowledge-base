# KB-AI-014 — 任务卡

## T0 表征测试（先固化行为）

- 红灯：写 `PromptRendererSnapshotTest`（渲染输出逐字节）、`DtoValueSnapshotTest`（枚举 name 与既有字符串一致）。
- 绿灯：测试在重构前即通过（表征基线）。

## T1 枚举化有限状态

- 红灯：枚举引用导致编译失败。
- 实现：`ApprovalAction`、`ProviderKind`、`CheckpointProviderKind`；
  替换 `approve`/`reject`、`mock`/`dashscope`/`openai`/`deepseek`、`postgres`/`memory` 裸比较。
- 绿灯：表征测试 + 定向测试。

## T2 常量化与配置化

- 红灯：常量引用导致编译失败。
- 实现：`BusinessConstants`；替换工具名、prompt 段落标签、重复错误消息；
  环境相关值归到既有 properties。
- 绿灯：表征测试 + 定向测试。

## T3 防回归扫描

- 红灯：脚本对含裸字面量的临时样例退出 1。
- 实现：`scripts/check-hardcoded-strings.py` + 白名单；接入 lint staged 前置。
- 绿灯：现有代码退出 0、样例退出 1。

## G4 收口

- 全量 mvn test EXIT=0；domain JDK-only；lint clean；本地 --no-ff 合并 dev；不 push/tag。
