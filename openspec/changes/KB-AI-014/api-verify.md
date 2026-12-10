# KB-AI-014 — API 验证记录

> 行为不变型重构，无新增 HTTP 契约；以表征测试 + 扫描脚本为证据。

## 验证清单

1. `PromptRendererSnapshotTest` 重构前后渲染输出一致。
2. 既有 controller 测试全部通过（DTO 字段值不变）。
3. `python scripts/check-hardcoded-strings.py` 对现有代码退出 0。
4. 临时插入裸字面量样例 → 脚本退出 1 并报出文件行号。

## 自动化证据

- 各卡定向测试 EXIT=0 留档；G4 全量 mvn test EXIT=0 留档。
