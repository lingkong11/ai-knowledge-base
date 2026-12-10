package com.ai.kb.modelgateway.domain;

import com.ai.kb.shared.domain.BusinessConstants;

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
        String system = bracket(BusinessConstants.PROMPT_LABEL_ROLE) + resolved.role()
                + "\n" + bracket(BusinessConstants.PROMPT_LABEL_TASK) + resolved.task()
                + "\n" + bracket(BusinessConstants.PROMPT_LABEL_FORMAT) + resolved.format();
        String user = bracket(resolved.context()) + safe(context)
                + "\n" + bracket(BusinessConstants.PROMPT_LABEL_QUESTION) + safe(question);
        return new LlmRequest(system, user);
    }

    private static String bracket(String label) {
        return "【" + label + "】";
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim();
    }
}
