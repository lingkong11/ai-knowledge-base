package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.domain.LlmResponse;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockLlmAdapterTest {

    @Test
    void threeCallsToSameQuestionProduceDifferentWording() {
        AtomicInteger index = new AtomicInteger();
        MockLlmAdapter adapter = new MockLlmAdapter(index::getAndIncrement, 0);
        LlmRequest request = new LlmRequest("system", "差旅报销标准是什么？");

        List<String> answers = IntStream.range(0, 3)
                .mapToObj(i -> adapter.call(request).text())
                .toList();

        assertEquals(3, new HashSet<>(answers).size());
        assertTrue(answers.stream().allMatch(text -> text.contains("30 天")));
    }

    @Test
    void callReturnsProviderAndTokenUsage() {
        MockLlmAdapter adapter = new MockLlmAdapter(() -> 0, 0);
        LlmRequest request = new LlmRequest("system", "问题");

        LlmResponse response = adapter.call(request);

        assertEquals("mock", response.provider());
        assertEquals(2, response.usage().promptTokens());
        assertEquals(response.usage().promptTokens() + response.usage().completionTokens(),
                response.usage().totalTokens());
    }
}
