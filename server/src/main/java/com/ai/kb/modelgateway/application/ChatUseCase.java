package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallNode;
import org.springframework.stereotype.Service;

/**
 * 聊天用例：只负责组装 Prompt 并调用模型端口，不感知具体 provider。
 */
@Service
public class ChatUseCase {

    private final LlmPort llmPort;
    private final PromptRenderer promptRenderer;
    private final PromptSpecResolver resolver;
    private final CallLogger callLogger;

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer) {
        this(llmPort, promptRenderer, null, null);
    }

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer, PromptSpecResolver resolver) {
        this(llmPort, promptRenderer, resolver, null);
    }

    public ChatUseCase(LlmPort llmPort, PromptRenderer promptRenderer, PromptSpecResolver resolver,
                       CallLogger callLogger) {
        this.llmPort = llmPort;
        this.promptRenderer = promptRenderer;
        this.resolver = resolver;
        this.callLogger = callLogger;
    }

    public LlmResponse chat(String question) {
        return chat(null, question);
    }

    public LlmResponse chat(String tenantId, String question) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            return llmPort.call(render(tenantId, question));
        } catch (RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            record(start, failure);
        }
    }

    public void stream(String question, LlmStreamSink sink) {
        stream(null, question, sink);
    }

    public void stream(String tenantId, String question, LlmStreamSink sink) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            llmPort.stream(render(tenantId, question), sink);
        } catch (RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            record(start, failure);
        }
    }

    private void record(long start, Throwable failure) {
        if (callLogger != null) {
            callLogger.record(CallNode.LLM, "INTERNAL", "llm-call",
                    (System.nanoTime() - start) / 1_000_000, failure == null, failure);
        }
    }

    private LlmRequest render(String tenantId, String question) {
        if (resolver == null) {
            return promptRenderer.render(question);
        }
        return promptRenderer.render(resolver.resolve(tenantId), question, "");
    }
}
