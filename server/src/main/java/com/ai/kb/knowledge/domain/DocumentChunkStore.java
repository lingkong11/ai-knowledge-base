package com.ai.kb.knowledge.domain;

import java.util.List;

/**
 * 切片持久化端口。save 以 (docId, chunk_index) 为幂等键，重跑只更新不新增。
 */
public interface DocumentChunkStore {

    void save(String docId, List<DocumentChunkDraft> drafts);

    int countByDoc(String docId);
}
