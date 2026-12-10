package com.ai.kb.modelgateway.domain;

/**
 * 用字符串拼接而非花括号占位符，避免与 JSON 内容冲突。
 */
public class PromptRenderer {

    private final PromptSpec spec;

    public PromptRenderer() {
        this(PromptSpec.knowledgeBase());
    }

    public PromptRenderer(PromptSpec spec) {
        this.spec = spec;
    }

    public LlmRequest render(String question) {
        return render(question, "");
    }

    public LlmRequest render(String question, String context) {
        return render(spec, question, context);
    }

    public LlmRequest render(PromptSpec resolved, String question, String context) {
        String system = "【角色】" + resolved.role()
                + "\n【任务】" + resolved.task()
                + "\n【格式】" + resolved.format();
        String user = "【" + resolved.context() + "】" + safe(context)
                + "\n【用户问题】" + safe(question);
        return new LlmRequest(system, user);
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
