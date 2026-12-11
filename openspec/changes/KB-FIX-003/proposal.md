# KB-FIX-003 — 上传文档报错 `The input texts limit 25.`

- 类型：Repair-Bug（外部 API 批量上限未在适配器处理）
- 日期：2026-12-11
- 状态：G1 已确认，内环中

## 现象

本机配置 `EMBEDDING_PROVIDER=dashscope` 上传文档时报错：

```text
The input texts limit 25.
```

KB-AI-015 冒烟用 2 个切片未触发；真实文档按 800 字/片切出 >25 片时必现。

## 根因

`DashScopeEmbedAdapter.embed()` 把全部切片一次性调用 `model.embed(texts)`。
DashScope 文本向量 API 单次 input 上限为 25 条，适配器未分批，超限直接抛异常。
`MockEmbedAdapter` 无此限制，因此 mock 场景掩盖了问题。

## 目标

1. `DashScopeEmbedAdapter` 按可配置批次大小分批调用底层模型，合并结果后再返回。
2. 批次大小通过 `embedding.batch-size` 配置，默认 25（与 DashScope 硬上限一致）。
3. 合并后的向量数量、维度与输入切片严格一一对应，`IngestUseCase` 校验不变。
4. Mock provider 行为不变。

## 非目标

- 不改 `EmbedPort` 契约、不改 `IngestUseCase`、不改前端。
- 不引入 SDK 之外的分批框架；不改重试/超时策略。
- 不 push、不打 tag；合并需用户确认。

## 验收

- 失败测试先红：模拟底层 25 上限，60 条文本一次性调用应抛错。
- 实现后：60 条文本分成 25/25/10 三批，全部成功，向量数=60；自定义批次 10 时分成 10/10/3。
- 空输入不触发底层调用；维度校验仍生效。
- 后端全量测试 green，覆盖率不低于 90.1%；lint（staged + dupes）零 block。
