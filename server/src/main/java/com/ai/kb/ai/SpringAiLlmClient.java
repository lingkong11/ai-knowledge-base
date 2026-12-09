package com.ai.kb.ai;

import com.ai.kb.entity.ModelConfig;
import com.ai.kb.service.ModelConfigService;
import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

/**
 * 基于 Spring AI Alibaba 的可切换 LLM 客户端。
 *
 * 百炼走 Spring AI Alibaba 的 DashScopeChatModel；DeepSeek/OpenAI 走其兼容的
 * chat/completions 协议（Spring AI 2.1 的 OpenAI 模块依赖官方 SDK，构造成本高，
 * 这里复用项目已验证的 WebClient 调用，对外仍统一为 LlmClient）。
 */
@Slf4j
@Component
public class SpringAiLlmClient implements LlmClient {

    private final ModelConfigService configService;
    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${llm.temperature:0.7}")
    private double temperature;

    @Value("${llm.max_tokens:2000}")
    private int maxTokens;

    public SpringAiLlmClient(ModelConfigService configService) {
        this.configService = configService;
        this.webClient = WebClient.builder()
                .codecs(c -> c.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public String chat(String prompt) {
        ModelConfig cfg = configService.current();
        String provider = normalize(cfg.getLlmProvider());
        String key = configService.llmKey();

        if ("mock".equals(provider) || key == null || key.isBlank()) {
            log.warn("[LlmClient] 无可用密钥或 mock 模式，返回演示文本 provider={}", provider);
            return demoAnswer(prompt);
        }

        return switch (provider) {
            case "bailian" -> callDashScope(cfg, key, prompt);
            case "deepseek", "openai" -> callOpenAiCompatible(cfg, key, prompt);
            default -> throw new IllegalStateException("不支持的 LLM 供应商: " + provider);
        };
    }

    @Override
    public String provider() {
        return normalize(configService.current().getLlmProvider());
    }

    @Override
    public String model() {
        return configService.current().getLlmModel();
    }

    /** 百炼：Spring AI Alibaba 原生 DashScopeChatModel。 */
    protected String callDashScope(ModelConfig cfg, String key, String prompt) {
        try {
            DashScopeApi api = DashScopeApi.builder().apiKey(key).build();
            DashScopeChatOptions options = DashScopeChatOptions.builder()
                    .model(cfg.getLlmModel())
                    .temperature(temperature)
                    .maxTokens(maxTokens)
                    .build();
            DashScopeChatModel model = DashScopeChatModel.builder()
                    .dashScopeApi(api)
                    .defaultOptions(options)
                    .build();
            ChatResponse response = model.call(new Prompt(List.<Message>of(new UserMessage(prompt))));
            return response.getResult().getOutput().getText();
        } catch (Exception e) {
            log.error("[LlmClient] 百炼调用失败: {}", e.getMessage(), e);
            throw new IllegalStateException("LLM 调用失败: " + e.getMessage(), e);
        }
    }

    /** DeepSeek/OpenAI：OpenAI 兼容 chat/completions（非流式）。 */
    protected String callOpenAiCompatible(ModelConfig cfg, String key, String prompt) {
        Map<String, Object> body = Map.of(
                "model", cfg.getLlmModel(),
                "messages", List.of(
                        Map.of("role", "user", "content", prompt)),
                "temperature", temperature,
                "max_tokens", maxTokens,
                "stream", false);
        try {
            String json = webClient.post()
                    .uri(cfg.getLlmApiUrl())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
            return extractContent(json);
        } catch (Exception e) {
            log.error("[LlmClient] OpenAI 兼容调用失败: {}", e.getMessage(), e);
            throw new IllegalStateException("LLM 调用失败: " + e.getMessage(), e);
        }
    }

    private String extractContent(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalStateException("LLM 返回空响应");
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode choices = root.get("choices");
            if (choices == null || !choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException("LLM 响应无 choices: " + json);
            }
            JsonNode content = choices.get(0).path("message").path("content");
            if (content.isMissingNode() || content.isNull()) {
                throw new IllegalStateException("LLM 响应无 content: " + json);
            }
            return content.asText();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("LLM 响应解析失败: " + e.getMessage(), e);
        }
    }

    private String normalize(String provider) {
        if (provider == null || provider.isBlank()) {
            return "mock";
        }
        return provider.toLowerCase();
    }

    private String demoAnswer(String prompt) {
        return "【演示模式】已收到问题：" + prompt
                + "。当前未配置有效的模型密钥，请在系统设置中配置百炼或 DeepSeek 的 API Key。";
    }
}
