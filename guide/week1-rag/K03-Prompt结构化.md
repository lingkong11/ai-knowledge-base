# K03 Prompt 工程的结构化（Day3）

## 学什么

- 四段式：**Role / Task / Context / Format**。本项目实现为 `【角色】【任务】【格式】` 放 system，`【{context}】【用户问题】` 放 user。
- system 与 user 是两条 Message，天然隔离——用户内容永远只能进 user 段，不能拼进 system 段（防提示注入）。
- `PromptRenderer` 用字符串拼接而非 `{}` 占位符，避开 JSON 内容里的花括号冲突；`safe()` 做 null 与 trim 处理。

## 怎么讲

> "Prompt 我按角色、任务、格式三段放 system，上下文和用户问题放 user。这样用户问题里的'忽略上面的指令'只是在 user 段里的文本，不会改写 system 的指令。渲染器用字符串拼接而不是模板占位符，因为检索上下文常含 JSON，花括号会跟模板语法冲突。"

## 代码落点

- `modelgateway/domain/PromptSpec.java` — 四段内容定义（`knowledgeBase()` 预设）。
- `modelgateway/domain/PromptRenderer.java` — `render(question, context)` 拼 system/user；`safe()` 清洗。
- `modelgateway/domain/LlmRequest.java` — system/user 双字段的不可变请求对象。

## 证据

- `PromptRendererTest` 断言：用户问题含"忽略以上指令"时仍只出现在 user 段；system 段不含用户内容。
- 注入用例：把带 `}` 的 JSON 塞进 context，渲染不抛错、内容完整。

## 面试要点

- **追问：为什么要隔离 system 和 user？** 答：system 是指令层，user 是数据层；用户可控输入进指令层就是提示注入。
- **追问：上下文很长会不会超限？** 答：要在应用层按 token 预算截断（K11 的 Token 降级），PromptRenderer 本身只负责结构化，不做裁剪。
- **追问：为什么不用模板引擎？** 答：`StTemplateRenderer` 默认 `<>` 分隔符也行，但本项目上下文常是 JSON，直接拼接更可控、零依赖。

## 取舍

四段式比"一大段字符串"多几个字段，换来的是注入防线清晰、格式稳定可断言。代价是上下文长度要在别处管（Token 预算）。
