package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.shared.domain.ProviderKind;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * embedding.* 配置绑定。默认值对应 qwen3.7-text-embedding-flash 的 1024 维。
 */
@ConfigurationProperties(prefix = "embedding")
public record EmbeddingProperties(String provider, Api api, String model, Integer dim, Integer batchSize) {

    /** DashScope 单次 input 上限 25 条。 */
    public static final int DEFAULT_BATCH_SIZE = 25;

    public EmbeddingProperties {
        provider = provider == null || provider.isBlank() ? ProviderKind.MOCK.configValue() : provider;
        api = api == null ? new Api("", "") : api;
        model = model == null || model.isBlank() ? "qwen3.7-text-embedding-flash" : model;
        dim = dim == null || dim <= 0 ? 1024 : dim;
        batchSize = batchSize == null || batchSize <= 0 ? DEFAULT_BATCH_SIZE : batchSize;
    }

    /** 兼容旧四参构造（测试与程序化调用）。 */
    public EmbeddingProperties(String provider, Api api, String model, Integer dim) {
        this(provider, api, model, dim, DEFAULT_BATCH_SIZE);
    }

    public record Api(String url, String key) {
        public Api {
            url = url == null ? "" : url;
            key = key == null ? "" : key;
        }
    }
}
