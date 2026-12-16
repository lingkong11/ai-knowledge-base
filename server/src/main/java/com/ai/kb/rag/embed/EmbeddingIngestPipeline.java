package com.ai.kb.rag.embed;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 真实向量版灌库管道（独立实现，不复用 mock / prod 版的灌库类）。
 *
 * <p>流程：构造带权限标签的原始 Document → TokenTextSplitter 按配置切块（标签自动继承）
 * → store.add() 内部自动调 document 侧 embedding 向量化并写入 pgvector。
 *
 * <p>切块参数（chunkSize / chunkOverlap / minChunkSizeChars）全部来自配置，不改代码即可调。
 */
public class EmbeddingIngestPipeline {

    private final VectorStore store;
    private final TokenTextSplitter splitter;

    public EmbeddingIngestPipeline(VectorStore store, EmbeddingProperties p) {
        this.store = store;
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(p.getChunkSize())
                .withChunkOverlap(p.getChunkOverlap())
                .withMinChunkSizeChars(p.getMinChunkSizeChars())
                .build();
    }

    /** 把一份带权限标签的原始文本切块并入库，返回切块数。 */
    public int ingest(String id, String text, String tenantId, String docType) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("tenant_id", tenantId);
        meta.put("doc_type", docType);
        meta.put("doc_id", id);
        Document doc = new Document(id, text, meta);

        List<Document> chunks = splitter.split(List.of(doc));  // 切块，metadata 自动继承
        store.add(chunks);                                     // 内部自动 embed + 写向量库
        return chunks.size();
    }
}
