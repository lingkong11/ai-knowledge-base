package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EmbeddingPortFactoryTest {

    @Test
    void mockPortReturnsDeterminational1024DimVectors() {
        EmbeddingProperties properties = new EmbeddingProperties("mock", new EmbeddingProperties.Api("", ""),
                "qwen3.7-text-embedding-flash", 1024);
        EmbedPort port = EmbeddingPortFactory.create(properties);

        List<float[]> vectors = port.embed(List.of("甲", "乙"));

        assertEquals(2, vectors.size());
        assertEquals(1024, vectors.get(0).length);
        assertEquals(1024, port.dim());
        assertEquals("mock", port.provider());
    }

    @Test
    void mockVectorsAreDeterministic() {
        EmbeddingProperties properties = new EmbeddingProperties("mock", new EmbeddingProperties.Api("", ""),
                "qwen3.7-text-embedding-flash", 1024);
        EmbedPort port = EmbeddingPortFactory.create(properties);

        float[] a = port.embed(List.of("同一句话")).get(0);
        float[] b = port.embed(List.of("同一句话")).get(0);

        assertEquals(a.length, b.length);
        for (int i = 0; i < a.length; i++) {
            assertEquals(a[i], b[i], 0.0001f);
        }
    }

    @Test
    void dashScopeWithKeyBuildsPort() {
        EmbeddingProperties properties = new EmbeddingProperties("dashscope",
                new EmbeddingProperties.Api("", "sk-test-key"),
                "qwen3.7-text-embedding-flash", 1024);

        EmbedPort port = EmbeddingPortFactory.create(properties);

        assertEquals("dashscope", port.provider());
        assertEquals(1024, port.dim());
    }

    @Test
    void unsupportedProviderFailsFast() {
        EmbeddingProperties properties = new EmbeddingProperties("gemini",
                new EmbeddingProperties.Api("", ""), "gemini-embedding", 768);

        assertThrows(IllegalStateException.class, () -> EmbeddingPortFactory.create(properties));
    }

    @Test
    void dashScopeWithoutKeyFailsFast() {
        EmbeddingProperties properties = new EmbeddingProperties("dashscope", new EmbeddingProperties.Api("", ""),
                "qwen3.7-text-embedding-flash", 1024);

        assertThrows(IllegalStateException.class, () -> EmbeddingPortFactory.create(properties));
    }
}
