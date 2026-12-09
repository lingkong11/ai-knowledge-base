package com.ai.kb.service;

import com.ai.kb.repository.ModelConfigRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModelConfigEnvBindingTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class);

    @Test
    void bindsUppercaseEnvNamesIntoDefaults() {
        Map<String, Object> env = new HashMap<>();
        env.put("LLM_PROVIDER", "bailian");
        env.put("LLM_API_URL", "https://dashscope.custom/v1/chat/completions");
        env.put("LLM_MODEL", "qwen-max");
        env.put("EMBEDDING_PROVIDER", "bailian");
        env.put("EMBEDDING_API_URL", "https://dashscope.custom/v1/embeddings");
        env.put("EMBEDDING_MODEL", "text-embedding-v3-custom");

        runner.withInitializer(ctx -> ctx.getEnvironment()
                        .getPropertySources()
                        .addFirst(new MapPropertySource("test-env", env)))
                .run(ctx -> {
                    ModelConfigService service = ctx.getBean(ModelConfigService.class);
                    var c = service.current();
                    assertEquals("bailian", c.getLlmProvider());
                    assertEquals("https://dashscope.custom/v1/chat/completions", c.getLlmApiUrl());
                    assertEquals("qwen-max", c.getLlmModel());
                    assertEquals("bailian", c.getEmbeddingProvider());
                    assertEquals("https://dashscope.custom/v1/embeddings", c.getEmbeddingApiUrl());
                    assertEquals("text-embedding-v3-custom", c.getEmbeddingModel());
                    assertEquals(1024, c.getEmbeddingDimension());
                });
    }

    @Configuration
    static class Config {
        @Bean
        ModelConfigRepository modelConfigRepository() {
            return Mockito.mock(ModelConfigRepository.class);
        }

        @Bean
        ModelConfigService modelConfigService(ModelConfigRepository repository) {
            return new ModelConfigService(repository);
        }
    }
}
