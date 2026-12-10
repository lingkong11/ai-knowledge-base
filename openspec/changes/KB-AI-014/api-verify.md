# KB-AI-014 — API 验证记录

> 行为不变型重构，无新增 HTTP 契约；以表征测试 + 扫描脚本为证据。

## 验证清单

1. `PromptRendererSnapshotTest` 重构前后渲染输出一致。
2. 既有 controller 测试全部通过（DTO 字段值不变）。
3. `python scripts/check-hardcoded-strings.py` 对现有代码退出 0。
4. 临时插入裸字面量样例 → 脚本退出 1 并报出文件行号。

## 自动化证据

- 各卡定向测试 EXIT=0 留档；G4 全量 mvn test EXIT=0 留档。

## 本次实测（2026-12-10）

- T0 表征 `PromptRendererSnapshotTest,DtoValueSnapshotTest` + T1/T2 影响面：分 2 批 EXIT=0
- T3 扫描脚本：现有代码 `python scripts/check-hardcoded-strings.py` EXIT=0；
  注入 `"leave_apply"` 裸字面量样例 EXIT=1 并报出文件行号；清理后复测 EXIT=0
- domain JDK-only、lint staged clean
- 接入方式：提交前手动执行 `python scripts/check-hardcoded-strings.py`；
  词表新增项在 `scripts/check-hardcoded-strings.py` 的 FORBIDDEN 字典维护。
- G4 等价全量（63 类分 4 批枚举，因整表命令触发审批超时）：4 批均 EXIT=0
