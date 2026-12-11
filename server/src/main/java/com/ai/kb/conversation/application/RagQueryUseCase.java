package com.ai.kb.conversation.application;

import com.ai.kb.conversation.domain.ContextBuilder;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.conversation.domain.SourceRef;
import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallNode;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * 带来源的 RAG 回答编排：检索 → 来源映射 → context → 模型 → RagAnswer。
 * 检索以函数注入，domain/application 不依赖 JDBC 基础设施。
 */
public class RagQueryUseCase {

    private final BiFunction<FilterSpec, String, List<RetrievedChunk>> search;
    private final PromptRenderer renderer;
    private final LlmPort llmPort;
    private final PromptSpecResolver resolver;
    private final ContextBuilder contextBuilder = new ContextBuilder();
    private final CallLogger callLogger;

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort) {
        this(search, renderer, llmPort, null, null);
    }

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort, PromptSpecResolver resolver) {
        this(search, renderer, llmPort, resolver, null);
    }

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort, PromptSpecResolver resolver,
                           CallLogger callLogger) {
        this.search = search;
        this.renderer = renderer;
        this.llmPort = llmPort;
        this.resolver = resolver;
        this.callLogger = callLogger;
    }

    public RagAnswer answer(FilterSpec spec, String question) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            List<SourceRef> sources = retrieveSources(spec, question);
            LlmRequest request = renderPrompt(spec, question, contextBuilder.build(sources));
            LlmResponse response = llmPort.call(request);
            TokenUsage usage = response.usage();
            return new RagAnswer(response.text(), sources,
                    usage.promptTokens(), usage.completionTokens(), usage.totalTokens());
        } catch (RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            if (callLogger != null) {
                callLogger.record(CallNode.LLM, "INTERNAL", "rag-answer",
                        (System.nanoTime() - start) / 1_000_000, failure == null, failure);
            }
        }
    }

    /** KB-AI-017：流式 RAG——复用检索与 prompt 组装，改走 LlmPort.stream 逐块输出。 */
    public void stream(FilterSpec spec, String question, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            List<SourceRef> sources = retrieveSources(spec, question);
            LlmRequest request = renderPrompt(spec, question, contextBuilder.build(sources));
            llmPort.stream(request, sink);
        } catch (RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            if (callLogger != null) {
                callLogger.record(CallNode.LLM, "INTERNAL", "rag-stream",
                        (System.nanoTime() - start) / 1_000_000, failure == null, failure);
            }
        }
    }

    private List<SourceRef> retrieveSources(FilterSpec spec, String question) {
        List<RetrievedChunk> hits = search.apply(spec, question);
        List<SourceRef> sources = new ArrayList<>();
        if (hits != null) {
            for (RetrievedChunk hit : hits) {
                sources.add(new SourceRef(hit.chunkId(), hit.docId(), hit.content(),
                        hit.score(), hit.source()));
            }
        }
        return sources;
    }

    private LlmRequest renderPrompt(FilterSpec spec, String question, String context) {
        return resolver == null
                ? renderer.render(question, context)
                : renderer.render(resolver.resolve(spec.tenantId()), question, context);
    }
}
