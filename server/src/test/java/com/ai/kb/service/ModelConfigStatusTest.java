package com.ai.kb.service;

import com.ai.kb.entity.ModelConfig;
import com.ai.kb.repository.ModelConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 问答页只读状态 VO 的契约测试：字段精确、demoMode 判定正确。 */
class ModelConfigStatusTest {

    private ModelConfigService service;

    @BeforeEach
    void setUp() {
        service = new ModelConfigService(Mockito.mock(ModelConfigRepository.class));
        ReflectionTestUtils.setField(service, "masterSecret", "test-master-secret-at-least-32-chars-long");
    }

    private ModelConfig config(String provider, boolean keyConfigured) {
        ModelConfig c = new ModelConfig();
        c.setLlmProvider(provider);
        c.setLlmApiUrl("https://secret.internal/v1");
        c.setLlmModel("secret-model");
        if (keyConfigured) {
            try {
                var m = ModelConfigService.class.getDeclaredMethod("encrypt", String.class);
                m.setAccessible(true);
                c.setLlmApiKeyEncrypted((String) m.invoke(service, "sk-secret-1234"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        return c;
    }

    @Test
    void statusVoContainsExactlyFrozenFields() {
        Map<String, Object> vo = service.toStatusVo(config("deepseek", true));
        assertEquals(3, vo.size());
        assertTrue(vo.containsKey("llmProvider"));
        assertTrue(vo.containsKey("llmKeyConfigured"));
        assertTrue(vo.containsKey("demoMode"));
    }

    @Test
    void statusVoNeverExposesDeploymentDetails() {
        String vo = service.toStatusVo(config("deepseek", true)).toString();
        assertFalse(vo.contains("secret.internal"));
        assertFalse(vo.contains("secret-model"));
        assertFalse(vo.contains("sk-secret-1234"));
        assertFalse(vo.contains("Masked"));
        assertFalse(vo.contains("embedding"));
    }

    @Test
    void demoModeTrueWhenKeyMissing() {
        Map<String, Object> vo = service.toStatusVo(config("deepseek", false));
        assertEquals(Boolean.FALSE, vo.get("llmKeyConfigured"));
        assertEquals(Boolean.TRUE, vo.get("demoMode"));
    }

    @Test
    void demoModeTrueWhenProviderIsMock() {
        Map<String, Object> vo = service.toStatusVo(config("mock", true));
        assertEquals(Boolean.TRUE, vo.get("llmKeyConfigured"));
        assertEquals(Boolean.TRUE, vo.get("demoMode"));
    }

    @Test
    void demoModeFalseWhenConfigured() {
        Map<String, Object> vo = service.toStatusVo(config("dashscope", true));
        assertEquals(Boolean.TRUE, vo.get("llmKeyConfigured"));
        assertEquals(Boolean.FALSE, vo.get("demoMode"));
    }
}
