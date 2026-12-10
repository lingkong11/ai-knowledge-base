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

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort) {
        this(search, renderer, llmPort, null);
    }

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort, PromptSpecResolver resolver) {
        this.search = search;
        this.renderer = renderer;
        this.llmPort = llmPort;
        this.resolver = resolver;
    }

    public RagAnswer answer(FilterSpec spec, String question) {
        List<RetrievedChunk> hits = search.apply(spec, question);
        List<SourceRef> sources = new ArrayList<>();
        if (hits != null) {
            for (RetrievedChunk hit : hits) {
                sources.add(new SourceRef(hit.chunkId(), hit.docId(), hit.content(),
                        hit.score(), hit.source()));
            }
        }
        String context = contextBuilder.build(sources);
        LlmRequest request = resolver == null
                ? renderer.render(question, context)
                : renderer.render(resolver.resolve(spec.tenantId()), question, context);
        LlmResponse response = llmPort.call(request);
        TokenUsage usage = response.usage();
        return new RagAnswer(response.text(), sources,
                usage.promptTokens(), usage.completionTokens(), usage.totalTokens());
    }
}
