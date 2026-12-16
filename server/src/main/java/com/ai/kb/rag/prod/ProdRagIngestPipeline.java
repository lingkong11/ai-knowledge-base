package com.ai.kb.rag.prod;

import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Day4 下午 · 生产版灌库管道（独立实现，不复用上午 mock 版的 RagIngestPipeline）。
 *
 * <p>流程与上午一致，只把向量库换成生产版注入的 {@link VectorStore}（这里是 PgVectorStore）：
 * 构造带权限标签的 Document → TokenTextSplitter 切块（标签自动继承）
 * → store.add() 内部自动调 docEmbed(document textType) 向量化并写入。
 *
 * <p>因为切块继承 metadata，权限标签（tenant_id / doc_type）在原始 Document 构造时就要放进去。
 */
public class ProdRagIngestPipeline {

    private final VectorStore store;
    private final TokenTextSplitter splitter;

    public ProdRagIngestPipeline(VectorStore store) {
        this.store = store;
        // chunkSize 按 token 计，中文一字≈1~2 token，给到 100 起步
        this.splitter = TokenTextSplitter.builder()
                .withChunkSize(100)
                .withChunkOverlap(20)
                .withMinChunkSizeChars(20)
                .build();
    }

    /** 把一份带权限标签的原始文本切块并入库，返回切块数。 */
    public int ingest(String id, String text, String tenantId, String docType) {
        Map<String, Object> meta = new HashMap<>();
        meta.put("tenant_id", tenantId);
        meta.put("doc_type", docType);
        meta.put("doc_id", id);
        Document doc = new Document(id, text, meta);   // 权限标签进原始 Document

        List<Document> chunks = splitter.split(List.of(doc));  // 切块，标签自动继承
        store.add(chunks);                              // add 内部自动 embed + 写向量库
        return chunks.size();
    }
}
