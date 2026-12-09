package com.ai.kb.ai;

import com.ai.kb.entity.ModelConfig;
import com.ai.kb.service.ModelConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.*;

/** 无真实密钥时也必须可测：锁定 mock 兜底、大小写归一化与未知供应商快速失败的边界。 */
class SpringAiLlmClientTest {

    private ModelConfigService configService;
    private SpringAiLlmClient client;

    @BeforeEach
    void setUp() {
        configService = Mockito.mock(ModelConfigService.class);
        client = new SpringAiLlmClient(configService);
    }

    private ModelConfig cfg(String provider) {
        ModelConfig c = new ModelConfig();
        c.setLlmProvider(provider);
        c.setLlmModel("test-model");
        c.setLlmApiUrl("http://localhost:9999/v1/chat/completions");
        return c;
    }

    @Test
    void mockProviderReturnsDemoWithoutKey() {
        Mockito.when(configService.current()).thenReturn(cfg("mock"));
        Mockito.when(configService.llmKey()).thenReturn("");

        String answer = client.chat("你好");

        assertTrue(answer.contains("演示模式"));
        assertTrue(answer.contains("你好"));
        assertEquals("mock", client.provider());
    }

    @Test
    void emptyKeyFallsBackToDemo() {
        ModelConfig c = cfg("deepseek");
        Mockito.when(configService.current()).thenReturn(c);
        Mockito.when(configService.llmKey()).thenReturn(null);

        String answer = client.chat("hi");

        assertTrue(answer.contains("演示模式"));
    }

    @Test
    void providerIsNormalizedToLowerCase() {
        Mockito.when(configService.current()).thenReturn(cfg("MOCK"));
        Mockito.when(configService.llmKey()).thenReturn("");
        assertEquals("mock", client.provider());
    }

    @Test
    void modelComesFromCurrentConfig() {
        Mockito.when(configService.current()).thenReturn(cfg("mock"));
        assertEquals("test-model", client.model());
    }

    @Test
    void unsupportedProviderThrows() {
        Mockito.when(configService.current()).thenReturn(cfg("unknown-vendor"));
        Mockito.when(configService.llmKey()).thenReturn("sk-test");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> client.chat("hi"));
        assertTrue(ex.getMessage().contains("不支持的 LLM 供应商"));
    }
}
