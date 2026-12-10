package com.ai.kb.shared.infrastructure;

import com.ai.kb.agent.application.ToolCallUseCase;
import com.ai.kb.agent.domain.ToolCallResult;
import com.ai.kb.agent.domain.ToolPort;
import com.ai.kb.agent.domain.ToolRegistry;
import com.ai.kb.conversation.application.RagQueryUseCase;
import com.ai.kb.conversation.domain.ContextBuilder;
import com.ai.kb.modelgateway.domain.LlmPort;
import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import com.ai.kb.modelgateway.domain.LlmStreamSink;
import com.ai.kb.modelgateway.domain.PromptRenderer;
import com.ai.kb.modelgateway.domain.TokenUsage;
import com.ai.kb.retrieval.application.HybridRetrievalUseCase;
import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.retrieval.domain.RrfFusion;
import com.ai.kb.retrieval.infrastructure.PermissionPreFilter;
import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallLogStore;
import com.ai.kb.shared.domain.CallNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证检索/LLM/工具三类业务节点注入 logger 后各产生一条同 traceId 日志。
 * HTTP 节点由 TraceIdFilterTest 覆盖。
 */
class CallPointInstrumentationTest {

    private final List<CallLog> logs = new ArrayList<>();
    private CallLogger logger;

    @BeforeEach
    void setUp() {
        logs.clear();
        logger = new CallLogger(new CallLogStore() {
            @Override
            public void append(CallLog log) {
                logs.add(log);
            }

            @Override
            public List<CallLog> findByTraceId(String traceId, String tenantId) {
                return List.of();
            }
        });
        MDC.put("traceId", "trace-chain");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void retrievalNodeLogged() {
        HybridRetrievalUseCase useCase = new HybridRetrievalUseCase(
                (spec, q) -> List.of(new CandidateChunk("c1", "d1", "t1", "kb1", "DOC", "内容", 1.0)),
                (spec, v) -> List.of(),
                new com.ai.kb.knowledge.domain.EmbedPort() {
                    @Override
                    public List<float[]> embed(List<String> texts) {
                        return List.of(new float[]{0.1f, 0.2f});
                    }

                    @Override
                    public int dim() {
                        return 2;
                    }

                    @Override
                    public String provider() {
                        return "mock";
                    }
                },
                new PermissionPreFilter(), new RrfFusion(), 60, logger);

        useCase.search(new FilterSpec("t1", List.of(), List.of(), 5), "问题");

        assertEquals(1, logs.size());
        assertEquals(CallNode.RETRIEVAL, logs.get(0).node());
        assertEquals("trace-chain", logs.get(0).traceId());
    }

    @Test
    void llmNodeLoggedThroughRagQuery() {
        LlmPort llm = new LlmPort() {
            @Override
            public LlmResponse call(LlmRequest request) {
                return new LlmResponse("答案", "mock", new TokenUsage(1, 1, 2));
            }

            @Override
            public void stream(LlmRequest request, LlmStreamSink sink) {
            }
        };
        RagQueryUseCase useCase = new RagQueryUseCase(
                (spec, q) -> List.of(), new PromptRenderer(), llm, null, logger);

        useCase.answer(new FilterSpec("t1", List.of(), List.of(), 5), "问题");

        assertEquals(1, logs.size());
        assertEquals(CallNode.LLM, logs.get(0).node());
        assertEquals("trace-chain", logs.get(0).traceId());
    }

    @Test
    void toolNodeLoggedOnSuccessAndFailure() {
        ToolPort tool = new ToolPort() {
            @Override
            public String name() {
                return "echo";
            }

            @Override
            public String description() {
                return "测试工具";
            }

            @Override
            public Class<?> argumentType() {
                return Args.class;
            }

            @Override
            public ToolCallResult execute(Object args) {
                return new ToolCallResult(true, "ok", null);
            }
        };
        ToolCallUseCase useCase = new ToolCallUseCase(new ToolRegistry(List.of(tool)), null, logger);
        useCase.call("echo", new Args());
        useCase.call("missing", new Args());

        assertEquals(2, logs.size());
        assertTrue(logs.stream().allMatch(l -> l.node() == CallNode.TOOL));
        assertTrue(logs.get(0).success());
        assertFalse(logs.get(1).success());
    }

    public static class Args {
    }
}
