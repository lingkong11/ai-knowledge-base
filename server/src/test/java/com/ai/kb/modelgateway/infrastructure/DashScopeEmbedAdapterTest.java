package com.ai.kb.modelgateway.infrastructure;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashScopeEmbedAdapterTest {

    /** 模拟 DashScope：单次 input 超过 25 即抛错。 */
    static class FakeDashScope {
        final int limit = 25;
        final List<Integer> batchSizes = new ArrayList<>();

        List<float[]> embed(List<String> texts) {
            batchSizes.add(texts.size());
            if (texts.size() > limit) {
                throw new IllegalStateException("The input texts limit 25.");
            }
            List<float[]> out = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                out.add(new float[]{0.1f, 0.2f, 0.3f, 0.4f});
            }
            return out;
        }
    }

    @Test
    void embedsInBatchesUnderProviderLimit() {
        FakeDashScope fake = new FakeDashScope();
        DashScopeEmbedAdapter adapter = new DashScopeEmbedAdapter(fake::embed, 4, 25);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            texts.add("text-" + i);
        }

        List<float[]> vectors = adapter.embed(texts);

        assertEquals(60, vectors.size());
        assertEquals(List.of(25, 25, 10), fake.batchSizes);
    }

    @Test
    void honorsCustomBatchSize() {
        FakeDashScope fake = new FakeDashScope();
        DashScopeEmbedAdapter adapter = new DashScopeEmbedAdapter(fake::embed, 4, 10);
        List<String> texts = new ArrayList<>();
        for (int i = 0; i < 23; i++) {
            texts.add("t" + i);
        }

        List<float[]> vectors = adapter.embed(texts);

        assertEquals(23, vectors.size());
        assertEquals(List.of(10, 10, 3), fake.batchSizes);
    }

    @Test
    void emptyInputDoesNotCallProvider() {
        FakeDashScope fake = new FakeDashScope();
        DashScopeEmbedAdapter adapter = new DashScopeEmbedAdapter(fake::embed, 4, 25);

        assertTrue(adapter.embed(List.of()).isEmpty());
        assertTrue(fake.batchSizes.isEmpty());
    }

    @Test
    void singleBatchUnderLimit() {
        FakeDashScope fake = new FakeDashScope();
        DashScopeEmbedAdapter adapter = new DashScopeEmbedAdapter(fake::embed, 4, 25);

        List<float[]> vectors = adapter.embed(List.of("a", "b"));

        assertEquals(2, vectors.size());
        assertEquals(List.of(2), fake.batchSizes);
    }

    @Test
    void propertiesDefaultBatchSizeIs25() {
        EmbeddingProperties properties = new EmbeddingProperties("dashscope",
                new EmbeddingProperties.Api("", "sk-test"),
                "qwen3.7-text-embedding-flash", 1024);

        assertEquals(25, properties.batchSize());
        assertEquals(25, EmbeddingProperties.DEFAULT_BATCH_SIZE);
    }

    @Test
    void propertiesAcceptsCustomBatchSize() {
        EmbeddingProperties properties = new EmbeddingProperties("dashscope",
                new EmbeddingProperties.Api("", "sk-test"),
                "qwen3.7-text-embedding-flash", 1024, 10);

        assertEquals(10, properties.batchSize());
    }

    @Test
    void dimensionMismatchStillFails() {
        FakeDashScope fake = new FakeDashScope();
        DashScopeEmbedAdapter adapter = new DashScopeEmbedAdapter(fake::embed, 8, 25);

        assertThrows(IllegalStateException.class, () -> adapter.embed(List.of("a")));
    }
}
