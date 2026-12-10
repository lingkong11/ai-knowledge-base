# KB-FIX-001 — 支持 deepseek 作为 LLM provider

- 类型：Repair-Bug（现有配置无法启动，属行为缺失）
- 日期：2026-12-10
- 状态：已完成（本地合并回 dev，未 push）

## 现象

`.env` 配置 `LLM_PROVIDER=deepseek` 后 Spring Boot 启动失败：

```text
Error creating bean with name 'llmPort' defined in ... LlmPortFactory.class:
Failed to instantiate [com.ai.kb.modelgateway.domain.LlmPort]:
Factory method 'llmPort' threw exception: 不支持的 LLM_PROVIDER: deepseek
```

## 根因

`LlmPortFactory.createBasePort()` 的 switch 只注册了 `mock` / `dashscope` / `openai`，
而 `.env.example` 早已把 DeepSeek 标注为 OpenAI 兼容端点，配置与代码不一致。

## 目标

1. `LLM_PROVIDER=deepseek` 可正常启动，走标准 Spring AI `ChatClient` 的 OpenAI 兼容实现。
2. baseUrl 留空时用官方默认 `https://api.deepseek.com/v1`。
3. baseUrl 被写成完整 `.../v1/chat/completions` 时自动剥离后缀，避免 SDK 二次拼接。

## 非目标

- 不改 `LLM_MODEL` 取值（由用户按 DeepSeek 官方模型名自行确认）。
- 不引入 DeepSeek 私有 SDK；不改 `openai` / `dashscope` 既有行为。
- 不 push、不打 tag、不发布。

## 验收

- 失败测试先复现原文报错（`LlmPortFactoryTest.deepSeekUsesStandardChatClientAdapter` 红）。
- 注册 deepseek 后定向测试转绿；`LLM_PROVIDER=deepseek` 上下文启动测试 exit 0。
- 全量测试、打包、lint（staged + dupes）全绿。

## SHALL 行为

- WHEN `LLM_PROVIDER=deepseek` THEN 工厂 SHALL 返回基于 `SpringAiLlmAdapter` 的端口。
- WHEN deepseek 且 `LLM_API_URL` 留空 THEN baseUrl SHALL 为 `https://api.deepseek.com/v1`。
- WHEN `LLM_API_URL` 以 `/chat/completions` 结尾 THEN 该后缀 SHALL 被剥离后再交给 SDK。
- WHEN deepseek 且 `LLM_API_KEY` 为空 THEN SHALL 快速失败并提示 `LLM_API_KEY`。
