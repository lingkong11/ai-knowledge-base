package com.ai.kb.conversation.application;

import com.ai.kb.agent.application.AgentSessionUseCase;
import com.ai.kb.agent.application.ReActCallResult;
import com.ai.kb.agent.domain.BrakeReason;
import com.ai.kb.conversation.domain.RagAnswer;
import com.ai.kb.conversation.domain.SourceRef;
import com.ai.kb.retrieval.domain.FilterSpec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OneShotQueryUseCaseTest {

    private static final FilterSpec SPEC = new FilterSpec("t1", List.of(), List.of(), 5);

    @Test
    void answersFirstThenCallsWriteToolAndCarriesThreadId() {
        List<String> order = new ArrayList<>();
        RagAnswer answer = new RagAnswer("制度：请假 2 天", List.of(
                new SourceRef("c1", "d1", "请假制度", 0.9, "vector")), 10, 5, 15);
        RagQueryUseCase rag = new RagQueryUseCase(
                (spec, q) -> {
                    order.add("search");
                    return List.of(new com.ai.kb.retrieval.domain.RetrievedChunk(
                            "c1", "d1", "请假制度", 0.9, "vector"));
                },
                new com.ai.kb.modelgateway.domain.PromptRenderer(),
                new StubLlm(answer));
        AgentSessionUseCase sessions = new AgentSessionUseCase(null, null) {
            @Override
            public ReActCallResult call(String threadId, String toolName, String argsJson) {
                order.add("call:" + threadId + ":" + toolName);
                return new ReActCallResult(false, "等待人工审批: leave_apply", BrakeReason.PAUSED);
            }
        };

        OneShotResult result = new OneShotQueryUseCase(rag, sessions, "leave_apply", "{\"days\":2}")
                .run(SPEC, "请假制度是什么？", "shot-1");

        assertEquals(List.of("search", "call:shot-1:leave_apply"), order, "先答后办");
        assertEquals("制度：请假 2 天", result.answer().answer());
        assertEquals(1, result.answer().sources().size());
        assertEquals("shot-1", result.threadId());
        assertEquals("leave_apply", result.toolName());
        assertEquals("等待人工审批: leave_apply", result.agentAnswer());
        assertEquals("PAUSED", result.brakeReason());
    }

    @Test
    void blankThreadIdIsRejected() {
        RagQueryUseCase rag = new RagQueryUseCase(
                (spec, q) -> List.of(),
                new com.ai.kb.modelgateway.domain.PromptRenderer(),
                new StubLlm(new RagAnswer("x", List.of(), 1, 1, 2)));
        OneShotQueryUseCase useCase = new OneShotQueryUseCase(rag, new AgentSessionUseCase(null, null),
                "leave_apply", "{}");

        assertThrows(IllegalArgumentException.class, () -> useCase.run(SPEC, "问题", " "));
    }

    private static final class StubLlm implements com.ai.kb.modelgateway.domain.LlmPort {
        private final RagAnswer answer;

        private StubLlm(RagAnswer answer) {
            this.answer = answer;
        }

        @Override
        public com.ai.kb.modelgateway.domain.LlmResponse call(com.ai.kb.modelgateway.domain.LlmRequest request) {
            return new com.ai.kb.modelgateway.domain.LlmResponse(answer.answer(), "fake",
                    com.ai.kb.modelgateway.domain.TokenUsage.of(answer.promptTokens(), answer.completionTokens()));
        }

        @Override
        public void stream(com.ai.kb.modelgateway.domain.LlmRequest request,
                           com.ai.kb.modelgateway.domain.LlmStreamSink sink) {
            throw new UnsupportedOperationException();
        }
    }
}
