package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.PromptSpec;
import com.ai.kb.modelgateway.domain.PromptSpec;
import com.ai.kb.modelgateway.domain.PromptSpecStore;
import com.ai.kb.modelgateway.domain.StoredPromptSpec;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PromptSpecResolverTest {

    private final List<StoredPromptSpec> presets = List.of(
            new StoredPromptSpec("KB_ASSISTANT", "默认角色", "默认任务", "默认片段", "默认格式", "默认"),
            new StoredPromptSpec("SUPPORT_AGENT", "客服角色", "客服任务", "客服片段", "客服格式", "客服"));
    private final PromptSpecStore store = new PromptSpecStore() {
        private String selected;
        @Override public Optional<StoredPromptSpec> findByCode(String code) {
            return presets.stream().filter(s -> s.code().equals(code)).findFirst();
        }
        @Override public List<StoredPromptSpec> all() { return presets; }
        @Override public Optional<String> selectedCode(String tenantId) { return Optional.ofNullable(selected); }
        @Override public void select(String tenantId, String code) { selected = code; }
    };

    @Test
    void defaultsWhenNoTenantSelection() {
        PromptSpec resolved = new PromptSpecResolver(store).resolve("t1");
        assertEquals("默认角色", resolved.role());
    }

    @Test
    void tenantSelectionOverridesDefault() {
        store.select("t1", "SUPPORT_AGENT");
        PromptSpec resolved = new PromptSpecResolver(store).resolve("t1");
        assertEquals("客服角色", resolved.role());
        assertEquals("客服片段", resolved.context());
    }

    @Test
    void unknownCodeFallsBackToDefault() {
        store.select("t1", "GHOST");
        PromptSpec resolved = new PromptSpecResolver(store).resolve("t1");
        assertEquals("默认角色", resolved.role());
    }

    @Test
    void blankRoleFallsBackToDefault() {
        PromptSpecStore blank = new PromptSpecStore() {
            @Override public Optional<StoredPromptSpec> findByCode(String code) {
                return Optional.of(new StoredPromptSpec(code, "", "", "", "", ""));
            }
            @Override public List<StoredPromptSpec> all() { return List.of(); }
            @Override public Optional<String> selectedCode(String tenantId) { return Optional.of("X"); }
            @Override public void select(String tenantId, String code) { }
        };
        assertEquals(PromptSpec.knowledgeBase().role(), new PromptSpecResolver(blank).resolve("t1").role());
    }
}
