package com.ai.kb.stream;


import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.core.retry.RetryTemplate;
import reactor.core.publisher.Flux;

import java.util.Objects;

public class DashScopeStreamClient implements StreamLlmClient {

    private final DashScopeChatModel chatModel;

    public DashScopeStreamClient(String apiKey, String model, Double temperature, RetryTemplate retryTemplate) {
        DashScopeApi api = DashScopeApi.builder().apiKey(apiKey).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(model)
                .temperature(temperature)
                .incrementalOutput(true)   // 关键：开启增量输出，才能逐 token 返回
                .build();
        this.chatModel = new DashScopeChatModel(api, options,
                ToolCallingManager.builder().build(), retryTemplate, ObservationRegistry.NOOP);
    }

    @Override
    public Flux<String> stream(String userMessage) {
        // stream(Prompt) 返回 Flux<ChatResponse>，需自行 .map 取文本片段
        return chatModel.stream(new Prompt(userMessage))
                .map(resp -> resp.getResult() != null && resp.getResult().getOutput() != null
                        ? Objects.requireNonNull(resp.getResult().getOutput().getText()) : "")
                .filter(text -> text != null && !text.isEmpty());
    }

    @Override
    public String provider() {
        // dashscope stream
        return "dashscope";
    }
}
