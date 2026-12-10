package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.shared.domain.ProviderKind;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * embedding.* 配置绑定。默认值对应 qwen3.7-text-embedding-flash 的 1024 维。
 */
@ConfigurationProperties(prefix = "embedding")
public record EmbeddingProperties(String provider, Api api, String model, Integer dim) {

    public EmbeddingProperties {
        provider = provider == null || provider.isBlank() ? ProviderKind.MOCK.configValue() : provider;
        api = api == null ? new Api("", "") : api;
        model = model == null || model.isBlank() ? "qwen3.7-text-embedding-flash" : model;
        dim = dim == null || dim <= 0 ? 1024 : dim;
    }

    public record Api(String url, String key) {
        public Api {
            url = url == null ? "" : url;
            key = key == null ? "" : key;
        }
    }
}
