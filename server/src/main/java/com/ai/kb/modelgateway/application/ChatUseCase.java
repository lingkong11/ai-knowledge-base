package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import org.springframework.stereotype.Service;

/**
 * 聊天用例：只负责组装 Prompt 并调用模型端口，不感知具体 provider。
 */
@Service
public class ChatUseCase {

    private final LlmPort llmPort;
    private final PromptRenderer promptRenderer;
    private final PromptSpecResolver resolver;

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer) {
        this(llmPort, promptRenderer, null);
    }

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer, PromptSpecResolver resolver) {
        this.llmPort = llmPort;
        this.promptRenderer = promptRenderer;
        this.resolver = resolver;
    }

    public LlmResponse chat(String question) {
        return chat(null, question);
    }

    public LlmResponse chat(String tenantId, String question) {
        return llmPort.call(render(tenantId, question));
    }

    public void stream(String question, LlmStreamSink sink) {
        stream(null, question, sink);
    }

    public void stream(String tenantId, String question, LlmStreamSink sink) {
        llmPort.stream(render(tenantId, question), sink);
    }

    private LlmRequest render(String tenantId, String question) {
        if (resolver == null) {
            return promptRenderer.render(question);
        }
        return promptRenderer.render(resolver.resolve(tenantId), question, "");
    }
}
