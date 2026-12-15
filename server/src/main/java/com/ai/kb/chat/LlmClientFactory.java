package com.ai.kb.chat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 工厂：根据配置决定装哪块"电池"。切换供应商只改配置，不改业务代码。
 */
@Configuration
public class LlmClientFactory {

    @Value("${llm.provider:mock}")
    private String provider;

    @Value("${llm.api.key:}")
    private String apiKey;

    @Value("${llm.model:qwen-plus}")
    private String model;

    @Value("${llm.temperature:0.8}")
    private Double temperature;

    @Bean
    public LlmClient llmClient() {
        if ("dashscope".equalsIgnoreCase(provider)) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("provider=dashscope 时必须配置 dashscope.api-key");
            }
            return new DashScopeLlmClient(apiKey, model, temperature);
        }
        return new MockLlmClient();
    }
}
