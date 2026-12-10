package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.LlmPort;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LlmPortFactoryTest {

    private static LlmProperties properties(String provider, String key) {
        return new LlmProperties(provider, new LlmProperties.Api("", key),
                "qwen-plus", 0.7, 2000, new LlmProperties.Chat(15000, 3, 300));
    }

    private static LlmProperties properties(String provider, String url, String key) {
        return new LlmProperties(provider, new LlmProperties.Api(url, key),
                "qwen-plus", 0.7, 2000, new LlmProperties.Chat(15000, 3, 300));
    }

    @Test
    void mockProviderNeedsNoKey() {
        LlmPort port = new LlmPortFactory(properties("mock", "")).createBasePort();
        assertInstanceOf(MockLlmAdapter.class, port);
    }

    @Test
    void dashScopeUsesStandardChatClientAdapter() {
        LlmPort port = new LlmPortFactory(properties("dashscope", "test-key-not-real")).createBasePort();
        assertInstanceOf(SpringAiLlmAdapter.class, port);
    }

    @Test
    void openAiUsesStandardChatClientAdapter() {
        LlmPort port = new LlmPortFactory(properties("openai", "test-key-not-real")).createBasePort();
        assertInstanceOf(SpringAiLlmAdapter.class, port);
    }

    @Test
    void deepSeekUsesStandardChatClientAdapter() {
        LlmPort port = new LlmPortFactory(properties("deepseek", "test-key-not-real")).createBasePort();
        assertInstanceOf(SpringAiLlmAdapter.class, port);
    }

    @Test
    void deepSeekWithoutKeyFailsWithConfigHint() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new LlmPortFactory(properties("deepseek", "")).createBasePort());
        assertTrue(error.getMessage().contains("LLM_API_KEY"));
    }

    @Test
    void deepSeekFallsBackToOfficialBaseUrl() {
        assertEquals("https://api.deepseek.com/v1",
                LlmPortFactory.normalizeBaseUrl("", "https://api.deepseek.com/v1"));
    }

    @Test
    void normalizeStripsCompletionPathFromConfiguredUrl() {
        assertEquals("https://api.deepseek.com/v1",
                LlmPortFactory.normalizeBaseUrl("https://api.deepseek.com/v1/chat/completions", ""));
    }

    @Test
    void normalizeKeepsCustomCompatibleBaseUrl() {
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                LlmPortFactory.normalizeBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1/", ""));
    }

    @Test
    void realProviderWithoutKeyFailsWithConfigHint() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new LlmPortFactory(properties("dashscope", "")).createBasePort());
        assertTrue(error.getMessage().contains("LLM_API_KEY"));
    }

    @Test
    void unknownProviderFailsFast() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new LlmPortFactory(properties("unknown", "")).createBasePort());
        assertTrue(error.getMessage().contains("LLM_PROVIDER"));
    }
}
