package com.ai.kb.rag.hybrid;

import com.ai.kb.rag.MockEmbeddingModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Day5 混合检索配置（独立包，Bean 全加 hybrid 前缀，与上午 rag / 下午 rag.prod 隔离）。
 *
 * <p>向量侧复用 MockEmbeddingModel 做离线召回（不依赖 Key），验证「融合机制」本身；
 * 进阶把 vectorStore 换成 Day4 的 pgvector + DashScopeEmbeddingModel 即为生产版，算法层不动。
 */
@Configuration
public class HybridRagConfig {

    /** 演示语料：10 篇带 doc_id/tenant_id/doc_type 标签的制度文档 */
    @Bean("hybridCorpus")
    public List<Document> hybridCorpus() {
        return List.of(
            d("d01", "t1", "PUBLIC", "差旅报销制度：一线城市住宿费每晚上限500元，其他城市300元。交通费实报实销，需出差结束后30天内提交报销申请。"),
            d("d02", "t1", "PUBLIC", "餐饮补贴标准：出差期间每日餐饮补贴80元，无需发票，随差旅报销单一并申请。"),
            d("d03", "t1", "HR_ONLY", "薪酬保密制度：员工薪资属于公司机密，不得打听或传播他人薪资，违者警告直至解除劳动合同。"),
            d("d04", "t1", "HR_ONLY", "薪资调整流程：每年3月统一调薪，由HR核算后通知本人，调薪结果不公开。"),
            d("d05", "t1", "PUBLIC", "年假制度：入职满一年享5天年假，每多一年加1天，上限15天。年假需提前3天在OA申请。"),
            d("d06", "t1", "PUBLIC", "考勤规则：工作日9:00上班，弹性30分钟内打卡有效。月度累计迟到3次以上扣绩效。"),
            d("d07", "t2", "PUBLIC", "t2差旅制度：合作方出差住宿每晚上限400元，交通实报实销，报销时限60天。"),
            d("d08", "t2", "PUBLIC", "t2采购流程：单笔采购超过5000元需部门经理审批，超过2万元需总经理审批。"),
            d("d09", "t1", "PUBLIC", "IT设备领用：新员工入职配发笔记本电脑一台，离职需归还，损坏按折旧价赔偿。"),
            d("d10", "t1", "PUBLIC", "信息安全规范：禁止将公司内部资料上传至外部网盘，违者按保密制度处理。")
        );
    }

    private Document d(String id, String tenant, String type, String text) {
        return new Document(id, text, Map.of("doc_id", id, "tenant_id", tenant, "doc_type", type));
    }

    @Bean("hybridVectorStore")
    public VectorStore hybridVectorStore(
            @org.springframework.beans.factory.annotation.Qualifier("hybridCorpus") List<Document> corpus) {
        // 方法内直接 new，不注册为 Bean：避免上午 RagConfig.simpleVectorStore(MockEmbeddingModel)
        // 按类型注入时看到两个 MockEmbeddingModel 而报歧义。真正做到了与上午代码零耦合。
        MockEmbeddingModel emb = new MockEmbeddingModel();   // 64 维确定性哈希，离线可跑
        SimpleVectorStore store = SimpleVectorStore.builder(emb).build();
        store.add(corpus);                        // add 内部自动 embed
        return store;
    }

    @Bean("hybridBm25")
    public Bm25Retriever hybridBm25(@org.springframework.beans.factory.annotation.Qualifier("hybridCorpus") List<Document> corpus) {
        return new Bm25Retriever(corpus);
    }

    @Bean("hybridRrf")
    public RrfFusion hybridRrf() {
        return new RrfFusion(RrfFusion.DEFAULT_K);
    }
}
