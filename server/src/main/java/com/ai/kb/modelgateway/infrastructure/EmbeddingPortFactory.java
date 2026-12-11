package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.shared.domain.ProviderKind;
import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.document.MetadataMode;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.retry.RetryTemplate;

import java.util.Locale;

/**
 * Embedding provider 工厂：新增 provider 只改此处，入库逻辑不变。
 */
@Configuration
@EnableConfigurationProperties(EmbeddingProperties.class)
public class EmbeddingPortFactory {

    private final EmbeddingProperties properties;

    public EmbeddingPortFactory(EmbeddingProperties properties) {
        this.properties = properties;
    }

    public static EmbedPort create(EmbeddingProperties properties) {
        String provider = properties.provider().toLowerCase(Locale.ROOT);
        ProviderKind kind = ProviderKind.fromConfigOrNull(provider);
        if (kind == null) {
            throw new IllegalStateException("不支持的 EMBEDDING_PROVIDER: " + provider);
        }
        return switch (kind) {
            case MOCK -> new MockEmbedAdapter(properties.dim());
            case DASHSCOPE -> dashScope(properties);
            default -> throw new IllegalStateException("不支持的 EMBEDDING_PROVIDER: " + provider);
        };
    }

    @Bean
    public EmbedPort embedPort() {
        return create(properties);
    }

    private static EmbedPort dashScope(EmbeddingProperties properties) {
        if (properties.api().key().isBlank()) {
            throw new IllegalStateException("EMBEDDING_PROVIDER=dashscope 需要配置 EMBEDDING_API_KEY");
        }
        DashScopeApi api = DashScopeApi.builder().apiKey(properties.api().key()).build();
        DashScopeEmbeddingOptions options = DashScopeEmbedAdapter.options(properties.model(), properties.dim());
        DashScopeEmbeddingModel model = new DashScopeEmbeddingModel(api, MetadataMode.NONE, options,
                new RetryTemplate(), ObservationRegistry.NOOP);
        return new DashScopeEmbedAdapter(model, properties.dim(), properties.batchSize());
    }
}
