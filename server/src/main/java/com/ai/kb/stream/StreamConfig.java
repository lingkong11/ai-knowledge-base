package com.ai.kb.stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import java.time.Duration;

@Configuration
public class StreamConfig {

    @Value("${llm.provider:mock}")
    private String provider;
    @Value("${llm.api.key:}")
    private String apiKey;
    @Value("${llm.model:qwen-plus}")
    private String model;
    @Value("${llm.temperature:0.8}")
    private Double temperature;

    @Bean
    public RetryTemplate retryTemplate() {
        RetryPolicy policy = RetryPolicy.builder()
                .maxRetries(4)
                .delay(Duration.ofMillis(200))
                .multiplier(2.0)
                .maxDelay(Duration.ofSeconds(2))
                .timeout(Duration.ofSeconds(30))
                .build();
        return new RetryTemplate(policy);
    }

    @Bean
    public StreamLlmClient streamLlmClient(RetryTemplate retryTemplate) {
        if ("dashscope".equalsIgnoreCase(provider)) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalStateException("provider=dashscope 时必须配置 llm.api.key");
            }
            return new DashScopeStreamClient(apiKey, model, temperature, retryTemplate);
        }
        return new MockStreamClient();
    }
}
