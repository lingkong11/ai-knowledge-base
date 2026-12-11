package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.application.ChatUseCase;
import com.ai.kb.modelgateway.application.MeteringLlmPort;
import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.application.ResilienceLlmPort;
import com.ai.kb.modelgateway.application.RetryingLlmPort;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.ProviderKind;
import org.springframework.beans.factory.annotation.Autowired;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.openai.client.OpenAIClient;
import com.openai.client.OpenAIClientImpl;
import com.openai.core.ClientOptions;
import com.openai.credential.BearerTokenCredential;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryTemplate;

import java.time.Duration;
import java.util.Locale;

/**
 * provider 工厂：新增模型只需在此注册，业务代码不变（开闭原则）。
 */
@Configuration
@EnableConfigurationProperties({LlmProperties.class, ResilienceProperties.class, TokenBudgetProperties.class})
public class LlmPortFactory {

    private final LlmProperties properties;
    private final ResilienceProperties resilience;
    private final TokenMeter meter;

    public LlmPortFactory(LlmProperties properties) {
        this(properties, new ResilienceProperties(0, 0, 0, 0, 0, 0), new TokenMeter());
    }

    @Autowired
    public LlmPortFactory(LlmProperties properties, ResilienceProperties resilience, TokenMeter meter) {
        this.properties = properties;
        this.resilience = resilience;
        this.meter = meter;
    }

    public LlmPort createBasePort() {
        String provider = properties.provider().toLowerCase(Locale.ROOT);
        ProviderKind kind = ProviderKind.fromConfigOrNull(provider);
        if (kind == null) {
            throw new IllegalStateException("不支持的 LLM_PROVIDER: " + provider);
        }
        return switch (kind) {
            case MOCK -> new MockLlmAdapter();
            case DASHSCOPE -> dashScopePort();
            case OPENAI -> openAiPort();
            case DEEPSEEK -> deepSeekPort();
        };
    }

    @Bean
    public LlmPort llmPort() {
        LlmPort retrying = new RetryingLlmPort(createBasePort(),
                properties.chat().maxAttempts(), properties.chat().backoffMs());
        LlmPort resilient = new ResilienceLlmPort(retrying, bulkhead(), circuitBreaker());
        return new MeteringLlmPort(resilient, meter);
    }

    private Bulkhead bulkhead() {
        return Bulkhead.of("llm", BulkheadConfig.custom()
                .maxConcurrentCalls(resilience.maxConcurrent())
                .maxWaitDuration(Duration.ZERO)
                .build());
    }

    private CircuitBreaker circuitBreaker() {
        return CircuitBreaker.of("llm", CircuitBreakerConfig.custom()
                .failureRateThreshold(resilience.failureRateThreshold())
                .minimumNumberOfCalls(resilience.minimumCalls())
                .slidingWindowSize(resilience.slidingWindowSize())
                .waitDurationInOpenState(Duration.ofMillis(resilience.openDurationMs()))
                .permittedNumberOfCallsInHalfOpenState(resilience.permittedHalfOpenCalls())
                .build());
    }

    @Bean
    public PromptRenderer promptRenderer() {
        return new PromptRenderer();
    }

    @Bean
    public ChatUseCase chatUseCase(LlmPort llmPort, PromptRenderer promptRenderer,
                                   PromptSpecResolver resolver, com.ai.kb.shared.application.CallLogger callLogger) {
        return new ChatUseCase(llmPort, promptRenderer, resolver, callLogger);
    }

    private LlmPort dashScopePort() {
        requireKey(ProviderKind.DASHSCOPE.configValue());
        DashScopeApi api = DashScopeApi.builder().apiKey(properties.api().key()).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(properties.model())
                .temperature(properties.temperature())
                .maxTokens(properties.maxTokens())
                .build();
        ChatModel model = new DashScopeChatModel(api, options,
                ToolCallingManager.builder().build(), new RetryTemplate(), ObservationRegistry.NOOP);
        return new SpringAiLlmAdapter(ChatClient.create(model), ProviderKind.DASHSCOPE.configValue(), properties.chat().timeoutMs());
    }

    private LlmPort deepSeekPort() {
        return openAiCompatiblePort(ProviderKind.DEEPSEEK.configValue(), "https://api.deepseek.com/v1");
    }

    private LlmPort openAiPort() {
        return openAiCompatiblePort(ProviderKind.OPENAI.configValue(), "");
    }

    private LlmPort openAiCompatiblePort(String provider, String defaultBaseUrl) {
        requireKey(provider);
        ClientOptions.Builder clientOptions = ClientOptions.builder()
                .httpClient(SpringAiOpenAiHttpClient.builder().build())
                .credential(BearerTokenCredential.create(properties.api().key()));
        String baseUrl = normalizeBaseUrl(properties.api().url(), defaultBaseUrl);
        if (!baseUrl.isBlank()) {
            clientOptions.baseUrl(baseUrl);
        }
        OpenAIClient client = new OpenAIClientImpl(clientOptions.build());
        OpenAiChatModel model = OpenAiChatModel.builder()
                .openAiClient(client)
                .openAiClientAsync(client.async())
                .options(OpenAiChatOptions.builder()
                        .model(properties.model())
                        .temperature(properties.temperature())
                        .maxTokens(properties.maxTokens())
                        .build())
                .build();
        return new SpringAiLlmAdapter(ChatClient.create(model), provider, properties.chat().timeoutMs());
    }

    /**
     * OpenAI 兼容 provider 的 baseUrl 归一化：SDK 会自行追加 /chat/completions，
     * 用户若已把该路径写进 URL 则会被拼接两次，故在此剥离。
     */
    static String normalizeBaseUrl(String configured, String defaultBaseUrl) {
        String url = configured == null ? "" : configured.trim();
        if (url.isEmpty()) {
            return defaultBaseUrl;
        }
        String suffix = "/chat/completions";
        if (url.endsWith(suffix)) {
            url = url.substring(0, url.length() - suffix.length());
        }
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private void requireKey(String provider) {
        if (properties.api().key().isBlank()) {
            throw new IllegalStateException("LLM_PROVIDER=" + provider + " 需要配置 LLM_API_KEY");
        }
    }
}
