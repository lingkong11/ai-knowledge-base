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
