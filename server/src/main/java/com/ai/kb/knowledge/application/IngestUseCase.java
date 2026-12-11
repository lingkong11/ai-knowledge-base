package com.ai.kb.knowledge.application;

import com.ai.kb.knowledge.domain.ChunkingPolicy;
import com.ai.kb.knowledge.domain.DocumentChunkDraft;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.ParsedDocument;
import com.ai.kb.knowledge.domain.TextParser;

import java.util.ArrayList;
import java.util.List;

/**
 * 入库用例：解析、分块、向量化、落库。单文档失败不中断批次。
 */
public class IngestUseCase {

    private final TextParser parser;
    private final ChunkingPolicy policy;
    private final EmbedPort embedPort;
    private final DocumentChunkStore store;
    private final int chunkSize;
    private final int overlap;

    public IngestUseCase(TextParser parser, ChunkingPolicy policy, EmbedPort embedPort,
                         DocumentChunkStore store, int chunkSize, int overlap) {
        this.parser = parser;
        this.policy = policy;
        this.embedPort = embedPort;
        this.store = store;
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public IngestResult ingest(ParsedDocument document) {
        return ingest(document, chunkSize, overlap);
    }

    public IngestResult ingest(ParsedDocument document, int effectiveChunkSize, int effectiveOverlap) {
        String text = parser.parse(document);
        List<DocumentChunkDraft> drafts = policy.chunk(text, document.fileName(), effectiveChunkSize, effectiveOverlap);
        List<String> contents = drafts.stream().map(DocumentChunkDraft::content).toList();
        List<float[]> vectors = embedPort.embed(contents);
        if (vectors.size() != drafts.size()) {
            throw new IllegalStateException("Embedding 返回数量与切片数不一致");
        }
        List<DocumentChunkDraft> withVectors = new ArrayList<>();
        for (int i = 0; i < drafts.size(); i++) {
            float[] vector = vectors.get(i);
            if (vector.length != embedPort.dim()) {
                throw new IllegalStateException("Embedding 维度 " + vector.length + " 与配置 " + embedPort.dim() + " 不一致");
            }
            withVectors.add(drafts.get(i).withEmbedding(vector));
        }
        store.save(document.id(), withVectors);
        return IngestResult.ok(document.id(), drafts.size());
    }

    public List<IngestResult> ingestBatch(List<ParsedDocument> documents) {
        List<IngestResult> results = new ArrayList<>();
        for (ParsedDocument document : documents) {
            try {
                results.add(ingest(document));
            } catch (RuntimeException e) {
                results.add(IngestResult.failed(document.id(), e.getMessage() == null ? e.toString() : e.getMessage()));
            }
        }
        return results;
    }
}
