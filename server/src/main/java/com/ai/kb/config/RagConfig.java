package com.ai.kb.config;

import com.ai.kb.rag.MockEmbeddingModel;
import com.ai.kb.rag.RagIngestPipeline;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

//@Configuration
public class RagConfig {
    @Bean
    public MockEmbeddingModel mockEmbeddingModel() {
        return new MockEmbeddingModel();
    }

    @Bean
    public SimpleVectorStore simpleVectorStore(MockEmbeddingModel embedding) {
        SimpleVectorStore store = SimpleVectorStore.builder(embedding).build();
        RagIngestPipeline pipe = new RagIngestPipeline(store);
        // 文档A：t1 公开差旅制度；文档B：t1 仅HR薪酬制度；文档C：t2 公开差旅制度
        pipe.ingest("doc-A", """
                差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元，其他城市 300 元。
                交通费实报实销。报销申请需在出差结束后 30 天内提交。发票必须是增值税专用发票。
                """, "t1", "PUBLIC");
        pipe.ingest("doc-B", """
                薪酬保密制度（仅限 HR）。员工薪酬信息属于公司机密，任何员工不得打听或传播他人薪资。
                违反者视情节给予警告直至解除劳动合同。薪资调整由 HR 统一通知本人。
                """, "t1", "HR_ONLY");
        pipe.ingest("doc-C", """
                差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元，其他城市 300 元。
                交通费实报实销。报销申请需在出差结束后 30 天内提交。发票必须是增值税专用发票。
                """, "t2", "PUBLIC");
        return store;
    }
}
