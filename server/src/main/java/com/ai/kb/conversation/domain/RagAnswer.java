package com.ai.kb.conversation.domain;

import java.util.List;

/**
 * 带来源的 RAG 回答。sources 归一为空列表而非 null，避免空检索时下游 NPE，
 * 也让「无依据」与「有依据」在 API 上以空数组明确区分。
 */
public record RagAnswer(String answer, List<SourceRef> sources,
                        int promptTokens, int completionTokens, int totalTokens,
                        boolean degraded, String reason) {

    public RagAnswer(String answer, List<SourceRef> sources,
                     int promptTokens, int completionTokens, int totalTokens) {
        this(answer, sources, promptTokens, completionTokens, totalTokens, false, null);
    }

    public RagAnswer {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }
}
