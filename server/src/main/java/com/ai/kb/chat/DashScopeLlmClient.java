package com.ai.kb.chat;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.core.retry.RetryTemplate;

/**
 * 真正的通义千问适配器：用 Spring AI Alibaba 标准 API，不手写 HTTP。
 */
public class DashScopeLlmClient implements LlmClient {

    private final ChatModel chatModel;
    private final String model;

    public DashScopeLlmClient(String apiKey, String model, Double temperature) {
        this.model = model;
        DashScopeApi api = DashScopeApi.builder().apiKey(apiKey).build();
        DashScopeChatOptions options = DashScopeChatOptions.builder()
                .model(model)
                .temperature(temperature)
                .build();
        this.chatModel = new DashScopeChatModel(api, options,
                ToolCallingManager.builder().build(),
                new RetryTemplate(),
                ObservationRegistry.NOOP);
    }

    @Override
    public String chat(String userMessage) {
        // 标准 API：call(String) 直接返回字符串，温度>0 时同一问题每次回答不同
        return chatModel.call(userMessage);
    }

    @Override
    public String provider() {
        return "dashscope（阿里百炼）/" + model;
    }
}
