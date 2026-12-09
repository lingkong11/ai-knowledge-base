package com.ai.kb.modelgateway.application;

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

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer) {
        this.llmPort = llmPort;
        this.promptRenderer = promptRenderer;
    }

    public LlmResponse chat(String question) {
        return llmPort.call(promptRenderer.render(question));
    }

    public void stream(String question, LlmStreamSink sink) {
        LlmRequest request = promptRenderer.render(question);
        llmPort.stream(request, sink);
    }
}
