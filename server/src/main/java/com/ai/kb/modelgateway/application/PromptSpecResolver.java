package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.PromptSpec;
import com.ai.kb.modelgateway.domain.PromptSpecStore;
import com.ai.kb.modelgateway.domain.StoredPromptSpec;

/**
 * 每次调用查库：管理端点改库后下一次渲染即生效，不引入缓存。
 */
public class PromptSpecResolver {

    static final String DEFAULT_CODE = "KB_ASSISTANT";

    private final PromptSpecStore store;

    public PromptSpecResolver(PromptSpecStore store) {
        this.store = store;
    }

    public PromptSpec resolve(String tenantId) {
        try {
            String code = store.selectedCode(tenantId).orElse(DEFAULT_CODE);
            StoredPromptSpec stored = store.findByCode(code).orElse(null);
            if (valid(stored)) {
                return toSpec(stored);
            }
        } catch (RuntimeException exception) {
            return PromptSpec.knowledgeBase();
        }
        return defaultSpec();
    }

    private PromptSpec defaultSpec() {
        try {
            StoredPromptSpec stored = store.findByCode(DEFAULT_CODE).orElse(null);
            if (stored != null && !blank(stored.role())) {
                return new PromptSpec(stored.role(), stored.task(),
                        stored.contextLabel(), stored.format());
            }
        } catch (RuntimeException exception) {
            return PromptSpec.knowledgeBase();
        }
        return PromptSpec.knowledgeBase();
    }

    private static boolean valid(StoredPromptSpec stored) {
        return stored != null && !blank(stored.role()) && !blank(stored.task())
                && !blank(stored.contextLabel()) && !blank(stored.format());
    }

    private static PromptSpec toSpec(StoredPromptSpec stored) {
        return new PromptSpec(stored.role(), stored.task(), stored.contextLabel(), stored.format());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
