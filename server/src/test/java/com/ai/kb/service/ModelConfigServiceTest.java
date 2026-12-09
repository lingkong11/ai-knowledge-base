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

    // ── 加解密往返 ──

    @Test
    void encryptDecryptRoundTrip() {
        String plain = "sk-very-secret-key-value";
        String encrypted = encrypt(plain);
        assertNotEquals(plain, encrypted);
        String decrypted = (String) invoke("decrypt", encrypted);
        assertEquals(plain, decrypted);
    }

    @Test
    void decryptHandlesNullOrBlank() {
        assertEquals("", invoke("decrypt", null));
        assertEquals("", invoke("decrypt", ""));
    }

    @Test
    void decryptReturnsEmptyOnCorruptedCipher() {
        assertEquals("", invoke("decrypt", "not-base64!!!"));
    }

    @Test
    void shortKeyIsMaskedAsStars() {
        var c = service.current();
        c.setLlmApiKeyEncrypted(encrypt("abcd"));
        assertEquals("****", service.toVo(c).get("llmApiKeyMasked"));
    }

    @Test
    void llmAndEmbeddingKeysReadDecrypted() {
        var c = service.current();
        c.setLlmApiKeyEncrypted(encrypt("sk-llm-key"));
        c.setEmbeddingApiKeyEncrypted(encrypt("sk-emb-key"));
        ReflectionTestUtils.setField(service, "cache", c);
        assertEquals("sk-llm-key", service.llmKey());
        assertEquals("sk-emb-key", service.embeddingKey());
    }

    // ── update 分支 ──

    @Test
    void updateSwitchesProviderAndAppliesPreset() {
        var repo = (ModelConfigRepository) ReflectionTestUtils.getField(service, "repository");
        Mockito.when(repo.findById(1L)).thenReturn(java.util.Optional.empty());
        ReflectionTestUtils.setField(service, "cache", null);
        var req = new com.ai.kb.entity.ModelConfig();
        req.setLlmProvider("bailian");
        req.setEmbeddingProvider("openai");

        service.update(req);

        var c = service.current();
        assertEquals("bailian", c.getLlmProvider());
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions", c.getLlmApiUrl());
        assertEquals("qwen-plus", c.getLlmModel());
        assertEquals("openai", c.getEmbeddingProvider());
        assertEquals(1536, c.getEmbeddingDimension());
        Mockito.verify(repo).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void updateKeepsExplicitUrlModelAndRagTopK() {
        var repo = (ModelConfigRepository) ReflectionTestUtils.getField(service, "repository");
        Mockito.when(repo.findById(1L)).thenReturn(java.util.Optional.empty());
        ReflectionTestUtils.setField(service, "cache", null);
        var req = new com.ai.kb.entity.ModelConfig();
        req.setLlmProvider("deepseek");
        req.setLlmApiUrl("https://custom.example/v1");
        req.setLlmModel("custom-model");
        req.setRagTopK(9);

        service.update(req);

        var c = service.current();
        assertEquals("https://custom.example/v1", c.getLlmApiUrl());
        assertEquals("custom-model", c.getLlmModel());
        assertEquals(9, c.getRagTopK());
    }

    @Test
    void updateIgnoresBlankKeys() {
        var repo = (ModelConfigRepository) ReflectionTestUtils.getField(service, "repository");
        Mockito.when(repo.findById(1L)).thenReturn(java.util.Optional.empty());
        ReflectionTestUtils.setField(service, "cache", null);
        var req = new com.ai.kb.entity.ModelConfig();
        req.setLlmApiKey("   ");
        req.setEmbeddingApiKey("");

        service.update(req);

        assertNull(service.current().getLlmApiKeyEncrypted());
        assertNull(service.current().getEmbeddingApiKeyEncrypted());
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
