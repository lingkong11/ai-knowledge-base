package com.ai.kb.conversation.application;

import com.ai.kb.conversation.domain.ContextBuilder;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.conversation.domain.SourceRef;
import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.application.TokenBudgetGuard;
import com.ai.kb.modelgateway.domain.LlmChunk;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallNode;
import com.ai.kb.shared.domain.DegradeReason;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * 带来源的 RAG 回答编排：检索 → 来源映射 → context → 预算守卫 → 模型 → RagAnswer。
 * 预算守卫可缺省，缺省时行为与 KB-AI-017 完全一致。
 */
public class RagQueryUseCase {

    private final BiFunction<FilterSpec, String, List<RetrievedChunk>> search;
    private final PromptRenderer renderer;
    private final LlmPort llmPort;
    private final PromptSpecResolver resolver;
    private final ContextBuilder contextBuilder = new ContextBuilder();
    private final CallLogger callLogger;
    private final TokenBudgetGuard budget;
    private final ContextTruncator truncator;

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
        this(search, renderer, llmPort, resolver, callLogger, null, null);
    }

    public RagQueryUseCase(BiFunction<FilterSpec, String, List<RetrievedChunk>> search,
                           PromptRenderer renderer, LlmPort llmPort, PromptSpecResolver resolver,
                           CallLogger callLogger, TokenBudgetGuard budget, ContextTruncator truncator) {
        this.search = search;
        this.renderer = renderer;
        this.llmPort = llmPort;
        this.resolver = resolver;
        this.callLogger = callLogger;
        this.budget = budget;
        this.truncator = truncator;
    }

    public RagAnswer answer(FilterSpec spec, String question) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            List<SourceRef> sources = retrieveSources(spec, question);
            Prepared prepared = prepare(spec, question, sources);
            if (prepared.skip()) {
                return new RagAnswer(budget.degradedAnswer(prepared.reason()), sources,
                        0, 0, 0, true, prepared.reason().name());
            }
            LlmResponse response = llmPort.call(prepared.request());
            TokenUsage usage = response.usage();
            String reason = prepared.reason() == null ? null : prepared.reason().name();
            return new RagAnswer(response.text(), sources,
                    usage.promptTokens(), usage.completionTokens(), usage.totalTokens(),
                    prepared.reason() != null, reason);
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

    /** KB-AI-017：流式 RAG；KB-AI-006：返回降级状态供 done 事件回显。 */
    public StreamResult stream(FilterSpec spec, String question,
                               com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            List<SourceRef> sources = retrieveSources(spec, question);
            Prepared prepared = prepare(spec, question, sources);
            if (prepared.skip()) {
                sink.accept(new LlmChunk(budget.degradedAnswer(prepared.reason()), false));
                sink.accept(LlmChunk.end());
                return new StreamResult(true, prepared.reason());
            }
            llmPort.stream(prepared.request(), sink);
            return new StreamResult(prepared.reason() != null, prepared.reason());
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

    private Prepared prepare(FilterSpec spec, String question, List<SourceRef> sources) {
        String context = contextBuilder.build(sources);
        LlmRequest request = renderPrompt(spec, question, context);
        if (budget == null) {
            return new Prepared(request, false, null);
        }
        if (budget.overTotalBudget()) {
            budget.mark(DegradeReason.TOKEN_BUDGET);
            return new Prepared(request, true, DegradeReason.TOKEN_BUDGET);
        }
        if (!budget.overPromptBudget(request)) {
            return new Prepared(request, false, null);
        }
        int maxContextChars = Math.max(0, context.length() - budget.overflowChars(request));
        ContextTruncator.Result truncated = truncator == null
                ? new ContextTruncator.Result(context, false)
                : truncator.fit(context, maxContextChars);
        if (!truncated.truncated()) {
            return new Prepared(request, false, null);
        }
        budget.mark(DegradeReason.CONTEXT_TRUNCATED);
        return new Prepared(renderPrompt(spec, question, truncated.context()),
                false, DegradeReason.CONTEXT_TRUNCATED);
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

    private record Prepared(LlmRequest request, boolean skip, DegradeReason reason) {
    }

    public record StreamResult(boolean degraded, DegradeReason reason) {
        public static StreamResult none() {
            return new StreamResult(false, null);
        }
    }
}
