package com.ai.kb.conversation.application;

import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RagQueryUseCaseTest {

    private static final FilterSpec SPEC = new FilterSpec("t1", List.of(), List.of(), 5);

    @Test
    void injectsRetrievedContextAndMapsSourcesFieldByField() {
        List<RetrievedChunk> hits = List.of(
                new RetrievedChunk("c1", "d1", "差旅标准 500 元", 0.91, "vector"),
                new RetrievedChunk("c2", "d2", "报销 30 天内", 0.85, "bm25"));
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmPort fakeLlm = new FakeLlm(request -> {
            captured.set(request);
            return new LlmResponse("依据制度：500 元", "fake", TokenUsage.of(20, 10));
        });

        RagAnswer answer = new RagQueryUseCase((spec, q) -> hits, new PromptRenderer(), fakeLlm)
                .answer(SPEC, "差旅标准是多少？");

        assertEquals("依据制度：500 元", answer.answer());
        assertEquals(2, answer.sources().size());
        assertEquals("c1", answer.sources().get(0).chunkId());
        assertEquals("d2", answer.sources().get(1).docId());
        assertEquals(0.91, answer.sources().get(0).score());
        assertEquals("bm25", answer.sources().get(1).source());
        assertEquals(30, answer.totalTokens());

        String user = captured.get().user();
        assertTrue(user.contains("检索到的制度片段"), "prompt 应有 context 段");
        assertTrue(user.contains("差旅标准 500 元"), "context 应含检索原文");
        assertTrue(user.contains("差旅标准是多少？"), "prompt 应含用户问题");
    }

    @Test
    void emptyHitsProduceNoSourcesAndStillCallModel() {
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        LlmPort fakeLlm = new FakeLlm(request -> {
            captured.set(request);
            return new LlmResponse("依据不足，暂不确定", "fake", TokenUsage.of(5, 5));
        });

        RagAnswer answer = new RagQueryUseCase((spec, q) -> List.of(), new PromptRenderer(), fakeLlm)
                .answer(SPEC, "未知制度？");

        assertEquals("依据不足，暂不确定", answer.answer());
        assertTrue(answer.sources().isEmpty(), "空检索不应编造来源");
        assertTrue(captured.get() != null, "空检索仍应调用模型");
    }

    @Test
    void streamsChunksWithRetrievedContext() {
        List<RetrievedChunk> hits = List.of(
                new RetrievedChunk("c1", "d1", "差旅标准 500 元", 0.91, "vector"));
        AtomicReference<LlmRequest> captured = new AtomicReference<>();
        java.util.List<String> chunks = new java.util.ArrayList<>();
        LlmPort streamLlm = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new UnsupportedOperationException("流式用例不应走 call");
            }

            @Override
            public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
                captured.set(request);
                sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("依据制度：", false));
                sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("500 元", false));
                sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("", true));
            }
        };

        new RagQueryUseCase((spec, q) -> hits, new PromptRenderer(), streamLlm)
                .stream(SPEC, "差旅标准？",
                        chunk -> { if (!chunk.done()) chunks.add(chunk.text()); });

        assertEquals(java.util.List.of("依据制度：", "500 元"), chunks);
        assertTrue(captured.get().user().contains("差旅标准 500 元"), "流式 prompt 应含检索 context");
        assertTrue(captured.get().user().contains("差旅标准？"), "流式 prompt 应含问题");
    }

    @Test
    void streamWithEmptyHitsStillEmitsChunks() {
        java.util.List<String> chunks = new java.util.ArrayList<>();
        LlmPort streamLlm = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new UnsupportedOperationException("流式用例不应走 call");
            }

            @Override
            public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
                sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("依据不足", false));
                sink.accept(new com.ai.kb.modelgateway.domain.LlmChunk("", true));
            }
        };

        new RagQueryUseCase((spec, q) -> java.util.List.of(), new PromptRenderer(), streamLlm)
                .stream(SPEC, "未知？", chunk -> { if (!chunk.done()) chunks.add(chunk.text()); });

        assertEquals(java.util.List.of("依据不足"), chunks);
    }

    @Test
    void streamFailureIsRecordedAndRethrown() {
        LlmPort failing = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
                throw new IllegalStateException("模型流失败");
            }
        };
        com.ai.kb.shared.application.CallLogger logger =
                org.mockito.Mockito.mock(com.ai.kb.shared.application.CallLogger.class);
        RagQueryUseCase useCase = new RagQueryUseCase((spec, q) -> List.of(),
                new PromptRenderer(), failing, null, logger);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> useCase.stream(SPEC, "问题", chunk -> { }));
        org.mockito.Mockito.verify(logger).record(
                org.mockito.ArgumentMatchers.eq(com.ai.kb.shared.domain.CallNode.LLM),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void answerFailureIsRecordedAndRethrown() {
        LlmPort failing = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                throw new IllegalStateException("模型调用失败");
            }

            @Override
            public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
                throw new UnsupportedOperationException();
            }
        };
        com.ai.kb.shared.application.CallLogger logger =
                org.mockito.Mockito.mock(com.ai.kb.shared.application.CallLogger.class);
        RagQueryUseCase useCase = new RagQueryUseCase((spec, q) -> List.of(),
                new PromptRenderer(), failing, null, logger);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> useCase.answer(SPEC, "问题"));
        org.mockito.Mockito.verify(logger).record(
                org.mockito.ArgumentMatchers.eq(com.ai.kb.shared.domain.CallNode.LLM),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.any());
    }

    @FunctionalInterface
    interface LlmCall {
        LlmResponse call(LlmRequest request);
    }

    private static final class FakeLlm implements LlmPort {
        private final LlmCall call;

        private FakeLlm(LlmCall call) {
            this.call = call;
        }

        @Override
        public LlmResponse call(LlmRequest request) {
            return call.call(request);
        }

        @Override
        public void stream(LlmRequest request, com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
            throw new UnsupportedOperationException("本测试不需要流式");
        }
    }
}
