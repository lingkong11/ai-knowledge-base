package com.ai.kb.retrieval.application;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import com.ai.kb.retrieval.domain.RrfFusion;
import com.ai.kb.retrieval.infrastructure.PermissionPreFilter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HybridRetrievalUseCaseTest {

    @Test
    void fusesBothSourcesAndDropsUnauthorizedCandidates() {
        AtomicReference<String> embeddedText = new AtomicReference<>();
        EmbedPort embed = stubEmbed(embeddedText);
        HybridRetrievalUseCase useCase = new HybridRetrievalUseCase(
                (spec, question) -> List.of(
                        candidate("a", "tenant-A", "kb-1", "POLICY", 0.9),
                        candidate("z", "tenant-B", "kb-1", "POLICY", 0.95)),
                (spec, vector) -> List.of(
                        candidate("b", "tenant-A", "kb-1", "POLICY", 0.8),
                        candidate("a", "tenant-A", "kb-1", "POLICY", 0.85)),
                embed, new PermissionPreFilter(), new RrfFusion(), 60);
        FilterSpec spec = new FilterSpec("tenant-A", List.of("kb-1"), List.of("POLICY"), 5);

        List<RetrievedChunk> result = useCase.search(spec, "差旅 报销");

        assertEquals(List.of("a", "b"), result.stream().map(RetrievedChunk::chunkId).toList());
        assertFalse(result.stream().anyMatch(chunk -> "z".equals(chunk.chunkId())));
        assertEquals("差旅 报销", embeddedText.get());
    }

    @Test
    void emptyBothSourcesReturnsEmpty() {
        HybridRetrievalUseCase useCase = new HybridRetrievalUseCase(
                (spec, question) -> List.of(),
                (spec, vector) -> List.of(),
                stubEmbed(new AtomicReference<>()), new PermissionPreFilter(), new RrfFusion(), 60);

        List<RetrievedChunk> result = useCase.search(new FilterSpec("t", List.of(), List.of(), 3), "问题");

        assertTrue(result.isEmpty());
    }

    @Test
    void rejectsNonPositiveK() {
        try {
            new HybridRetrievalUseCase((spec, question) -> List.of(), (spec, vector) -> List.of(),
                    stubEmbed(new AtomicReference<>()), new PermissionPreFilter(), new RrfFusion(), 0);
            throw new AssertionError("k=0 应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("k"));
        }
    }

    private static EmbedPort stubEmbed(AtomicReference<String> captured) {
        return new EmbedPort() {
            @Override
            public List<float[]> embed(List<String> texts) {
                captured.set(texts.get(0));
                return List.of(new float[]{0.1f, 0.2f, 0.3f, 0.4f});
            }

            @Override
            public int dim() {
                return 4;
            }

            @Override
            public String provider() {
                return "stub";
            }
        };
    }

    private static CandidateChunk candidate(String chunkId, String tenantId, String kbId, String docType, double score) {
        return new CandidateChunk(chunkId, "doc-" + chunkId, tenantId, kbId, docType, "内容" + chunkId, score);
    }
}
