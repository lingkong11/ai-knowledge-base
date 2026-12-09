package com.ai.kb.service;

import com.ai.kb.repository.ModelConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ModelConfigServiceTest {

    private ModelConfigService service;

    @BeforeEach
    void setUp() {
        service = new ModelConfigService(Mockito.mock(ModelConfigRepository.class));
        ReflectionTestUtils.setField(service, "masterSecret", "test-master-secret-at-least-32-chars-long");
        ReflectionTestUtils.setField(service, "envLlmKey", "");
        ReflectionTestUtils.setField(service, "envEmbeddingKey", "");
    }

    @Test
    void envProviderAndUrlsBecomeDefaults() {
        ReflectionTestUtils.setField(service, "envLlmProvider", "bailian");
        ReflectionTestUtils.setField(service, "envLlmUrl", "https://dashscope.custom/v1/chat");
        ReflectionTestUtils.setField(service, "envLlmModel", "qwen-max");
        ReflectionTestUtils.setField(service, "envEmbeddingProvider", "bailian");
        ReflectionTestUtils.setField(service, "envEmbeddingUrl", "https://dashscope.custom/v1/embeddings");
        ReflectionTestUtils.setField(service, "envEmbeddingModel", "text-embedding-v3-custom");

        var c = service.current();
        assertEquals("bailian", c.getLlmProvider());
        assertEquals("https://dashscope.custom/v1/chat", c.getLlmApiUrl());
        assertEquals("qwen-max", c.getLlmModel());
        assertEquals("bailian", c.getEmbeddingProvider());
        assertEquals("https://dashscope.custom/v1/embeddings", c.getEmbeddingApiUrl());
        assertEquals("text-embedding-v3-custom", c.getEmbeddingModel());
        assertEquals(1024, c.getEmbeddingDimension());
    }

    @Test
    void envProviderSelectsPresetWhenUrlAndModelBlank() {
        ReflectionTestUtils.setField(service, "envLlmProvider", "bailian");
        ReflectionTestUtils.setField(service, "envEmbeddingProvider", "bailian");

        var c = service.current();
        assertEquals("bailian", c.getLlmProvider());
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions", c.getLlmApiUrl());
        assertEquals("qwen-plus", c.getLlmModel());
        assertEquals(1024, c.getEmbeddingDimension());
    }

    @Test
    void masksKeyLeavingOnlyLastFour() {
        var c = service.current();
        c.setLlmApiKeyEncrypted(encrypt("sk-abcdef123456"));
        Map<String, Object> vo = service.toVo(c);
        assertEquals("sk-****3456", vo.get("llmApiKeyMasked"));
        assertTrue((Boolean) vo.get("llmKeyConfigured"));
    }

    @Test
    void maskedVoNeverContainsFullKey() {
        var c = service.current();
        String full = "sk-abcdef123456";
        c.setLlmApiKeyEncrypted(encrypt(full));
        String vo = service.toVo(c).toString();
        assertFalse(vo.contains(full));
    }

    private String encrypt(String plain) {
        return (String) invoke("encrypt", plain);
    }

    private Object invoke(String name, Object arg) {
        try {
            var m = ModelConfigService.class.getDeclaredMethod(name, String.class);
            m.setAccessible(true);
            return m.invoke(service, arg);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
