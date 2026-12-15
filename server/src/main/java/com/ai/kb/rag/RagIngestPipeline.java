package com.ai.kb.rag;


import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;

import java.util.*;

/** RAG 入库管道：解析(构造Document) → 语义分块 → 写入向量库 */
public class RagIngestPipeline {

    private final SimpleVectorStore store;
    private final TokenTextSplitter splitter;

    public RagIngestPipeline(SimpleVectorStore store) {
        this.store = store;
        // chunkSize 按 token 计；中文一字≈1~2 token，所以给到 100
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(100)
                .withChunkOverlap(20)
                .withMinChunkSizeChars(20)
                .build();
    }

    /** 把一份带元数据的原始文本切块并入库 */
    public int ingest(String id, String text, String tenantId, String docType) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("tenant_id", tenantId);
        meta.put("doc_type", docType);
        meta.put("doc_id", id);
        Document doc = new Document(id, text, meta);   // 权限标签进原始 Document

        List<Document> chunks = splitter.split(List.of(doc));  // 切块，标签自动继承
        store.add(chunks);                              // add 内部自动向量化（SimpleVectorStore.java:125）
        return chunks.size();
    }
}
