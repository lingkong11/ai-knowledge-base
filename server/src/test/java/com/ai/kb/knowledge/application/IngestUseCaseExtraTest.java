package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.ChunkingPolicy;
import com.ai.kb.knowledge.domain.DocumentChunkDraft;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.ParsedDocument;
import com.ai.kb.knowledge.domain.TextParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IngestUseCaseExtraTest {

    @Test
    void embeddingCountAndDimensionMismatchRejected() {
        TextParser parser = mock(TextParser.class);
        ChunkingPolicy policy = mock(ChunkingPolicy.class);
        EmbedPort embedPort = mock(EmbedPort.class);
        DocumentChunkStore store = mock(DocumentChunkStore.class);
        when(parser.parse(any(ParsedDocument.class))).thenReturn("正文");
        when(policy.chunk(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(new DocumentChunkDraft(0, "正文", "标题")));
        ParsedDocument doc = new ParsedDocument("doc-1", "kb-1", "t1", "a.txt", "");

        when(embedPort.embed(anyList())).thenReturn(List.of());
        assertThrows(IllegalStateException.class,
                () -> new IngestUseCase(parser, policy, embedPort, store, 800, 80).ingest(doc));

        when(embedPort.embed(anyList())).thenReturn(List.of(new float[]{0.1f, 0.2f}));
        when(embedPort.dim()).thenReturn(1);
        assertThrows(IllegalStateException.class,
                () -> new IngestUseCase(parser, policy, embedPort, store, 800, 80).ingest(doc));
    }

    @Test
    void batchFailureIsCapturedWithoutAborting() {
        TextParser parser = mock(TextParser.class);
        ChunkingPolicy policy = mock(ChunkingPolicy.class);
        EmbedPort embedPort = mock(EmbedPort.class);
        DocumentChunkStore store = mock(DocumentChunkStore.class);

        when(parser.parse(any(ParsedDocument.class)))
                .thenReturn("正文").thenThrow(new IllegalStateException("解析失败"));
        when(policy.chunk(anyString(), anyString(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of(new DocumentChunkDraft(0, "正文", "标题")));
        when(embedPort.embed(anyList())).thenReturn(List.of(new float[]{0.1f}));
        when(embedPort.dim()).thenReturn(1);

        IngestUseCase useCase = new IngestUseCase(parser, policy, embedPort, store, 800, 80);
        List<IngestResult> results = useCase.ingestBatch(List.of(
                new ParsedDocument("doc-1", "kb-1", "t1", "a.txt", ""),
                new ParsedDocument("doc-2", "kb-1", "t1", "b.txt", "")));

        assertEquals(2, results.size());
        assertEquals("OK", results.get(0).status());
        assertEquals("FAILED", results.get(1).status());
        assertEquals("解析失败", results.get(1).error());
    }
}
