package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.ChunkingPolicy;
import com.ai.kb.knowledge.domain.DocumentChunkDraft;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.ParsedDocument;
import com.ai.kb.knowledge.domain.TextParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IngestUseCaseTest {

    @Test
    void reingestingSameDocumentDoesNotDuplicateChunks() {
        InMemoryStore store = new InMemoryStore();
        IngestUseCase useCase = new IngestUseCase(new StubParser("标题\n段一。\n\n段二。"),
                new ChunkingPolicy(), new FixedEmbedPort(), store, 40, 4);
        ParsedDocument doc = new ParsedDocument("doc-1", "kb-1", "t1", "制度.txt", "标题\n段一。\n\n段二。");

        IngestResult first = useCase.ingest(doc);
        IngestResult second = useCase.ingest(doc);

        assertEquals(3, first.chunkCount());
        assertEquals(first.chunkCount(), second.chunkCount());
        assertEquals(first.chunkCount(), store.countByDoc("doc-1"));
    }

    @Test
    void failedDocumentDoesNotBlockBatch() {
        InMemoryStore store = new InMemoryStore();
        TextParser failing = document -> {
            if ("doc-bad".equals(document.id())) {
                throw new IllegalArgumentException("解析失败");
            }
            return document.rawText();
        };
        IngestUseCase useCase = new IngestUseCase(failing, new ChunkingPolicy(), new FixedEmbedPort(),
                store, 40, 4);
        ParsedDocument bad = new ParsedDocument("doc-bad", "kb-1", "t1", "坏.txt", "内容");
        ParsedDocument good = new ParsedDocument("doc-good", "kb-1", "t1", "好.txt", "标题\n内容。");

        List<IngestResult> results = useCase.ingestBatch(List.of(bad, good));

        assertEquals(2, results.size());
        assertEquals("FAILED", results.get(0).status());
        assertTrue(results.get(0).error().contains("解析失败"));
        assertEquals("OK", results.get(1).status());
        assertTrue(store.countByDoc("doc-good") > 0);
        assertFalse(store.countByDoc("doc-bad") > 0);
    }

    private static class StubParser implements TextParser {
        private final String text;

        StubParser(String text) {
            this.text = text;
        }

        @Override
        public String parse(ParsedDocument document) {
            return text;
        }
    }

    private static class FixedEmbedPort implements EmbedPort {
        @Override
        public List<float[]> embed(List<String> texts) {
            List<float[]> out = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                float[] vector = new float[1024];
                vector[0] = i + 1;
                out.add(vector);
            }
            return out;
        }

        @Override
        public int dim() {
            return 1024;
        }

        @Override
        public String provider() {
            return "stub";
        }
    }

    private static class InMemoryStore implements DocumentChunkStore {
        private final Map<String, List<DocumentChunkDraft>> rows = new LinkedHashMap<>();

        @Override
        public void save(String docId, List<DocumentChunkDraft> drafts) {
            rows.put(docId, new ArrayList<>(drafts));
        }

        @Override
        public int countByDoc(String docId) {
            List<DocumentChunkDraft> found = rows.get(docId);
            return found == null ? 0 : found.size();
        }
    }
}
