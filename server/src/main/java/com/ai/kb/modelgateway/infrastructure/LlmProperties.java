package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.shared.domain.ProviderKind;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * llm.* 配置绑定。默认值保证无环境变量时也能启动（mock provider）。
 */
@ConfigurationProperties(prefix = "llm")
public record LlmProperties(
        String provider,
        Api api,
        String model,
        Double temperature,
        Integer maxTokens,
        Chat chat) {

    public LlmProperties {
        provider = provider == null || provider.isBlank() ? ProviderKind.MOCK.configValue() : provider;
        api = api == null ? new Api("", "") : api;
        model = model == null || model.isBlank() ? "qwen-plus" : model;
        temperature = temperature == null ? 0.7 : temperature;
        maxTokens = maxTokens == null ? 2000 : maxTokens;
        chat = chat == null ? new Chat(15000, 3, 300) : chat;
    }

    public record Api(String url, String key) {
        public Api {
            url = url == null ? "" : url;
            key = key == null ? "" : key;
        }
    }

    public record Chat(int timeoutMs, int maxAttempts, int backoffMs) {
    }
}
