package com.ai.kb.rag.prod;

import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorFilterExpressionConverter;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Day4 下午 · 生产版检索接口（独立实现，不复用上午 mock 版的 RagQueryController）。
 *
 * <p>URL 前缀 /rag-prod 与上午的 /rag 完全隔离；只在 prod profile 下加载。
 * 权限过滤走 PgVectorStore 下推 SQL：Filter.Expression → metadata::jsonb @@ '...'::jsonpath，
 * 在数据库层、向量距离计算之前裁掉无权数据。
 */
@RestController
@RequestMapping("/rag-prod")
@Profile("prod")
public class ProdRagQueryController {

    private final PgVectorStore store;
    private final DashScopeEmbeddingModel queryEmbed;

    public ProdRagQueryController(
            @Qualifier("prodPgVectorStore") PgVectorStore store,
            @Qualifier("prodQueryEmbeddingModel") DashScopeEmbeddingModel queryEmbed) {
        this.store = store;
        this.queryEmbed = queryEmbed;
    }

    /**
     * 带权限预过滤的检索。
     * 关键：先用 queryEmbed（textType=query）把问题编码成向量，再走
     * similaritySearch(float[], request) 重载——query 用 query 编码，与入库的 document 编码同空间。
     * filterExpression 由 PgVectorStore 下推成 SQL WHERE，先于距离计算生效。
     */
    @GetMapping("/search")
    public String search(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q,
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "") String docType) {

        FilterExpressionBuilder b = new FilterExpressionBuilder();
        // docType 留空 → 只按 tenant 过滤（用于演示"挡住跨租户但 HR 仍泄露"）；
        // 给了 docType → 双过滤（生产正确姿势）。
        Filter.Expression filter = (docType == null || docType.isBlank())
                ? b.eq("tenant_id", tenantId).build()
                : b.and(b.eq("tenant_id", tenantId), b.eq("doc_type", docType)).build();

        float[] queryVector = queryEmbed.embed(q);   // query textType 编码
        SearchRequest request = SearchRequest.builder()
                .query(q)
                .topK(5)
                .similarityThreshold(0.0)
                .filterExpression(filter)
                .build();

        List<Document> hits = store.similaritySearch(queryVector, request);
        StringBuilder sb = new StringBuilder()
                .append("查询：").append(q)
                .append(" | 权限范围：tenant=").append(tenantId)
                .append(", type=").append(docType.isBlank() ? "(不限)" : docType).append("\n");
        for (Document d : hits) {
            sb.append(String.format("  [doc_id=%s] tenant=%s type=%s score=%.4f :: %s%n",
                    d.getMetadata().get("doc_id"),
                    d.getMetadata().get("tenant_id"),
                    d.getMetadata().get("doc_type"),
                    d.getScore() == null ? -1 : d.getScore(),
                    String.valueOf(d.getText()).replace("\n", " ")));
        }
        if (hits.isEmpty()) sb.append("  (无命中)");
        return sb.toString();
    }

    /** 危险对照：故意不加过滤，演示跨租户 + 越权泄露。 */
    @GetMapping("/search-unsafe")
    public String searchUnsafe(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q) {
        float[] queryVector = queryEmbed.embed(q);
        SearchRequest request = SearchRequest.builder()
                .query(q).topK(5).similarityThreshold(0.0).build();  // 无 filter = 全放行
        List<Document> hits = store.similaritySearch(queryVector, request);
        StringBuilder sb = new StringBuilder("【无过滤·危险】所有租户/所有类型都会返回：\n");
        for (Document d : hits) {
            sb.append(String.format("  [doc_id=%s] tenant=%s type=%s score=%.4f :: %s%n",
                    d.getMetadata().get("doc_id"),
                    d.getMetadata().get("tenant_id"),
                    d.getMetadata().get("doc_type"),
                    d.getScore() == null ? -1 : d.getScore(),
                    String.valueOf(d.getText()).replace("\n", " ")));
        }
        return sb.toString();
    }

    /**
     * 教学端点：把 Filter 表达式下推后的 SQL 谓词直接打印出来，
     * 让"过滤下推到数据库"这件事肉眼可见（不是 Java 内存过滤）。
     */
    @GetMapping("/filter-sql")
    public String filterSql(
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "PUBLIC") String docType) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        Filter.Expression filter = b.and(
                b.eq("tenant_id", tenantId),
                b.eq("doc_type", docType)).build();
        String jsonpath = new PgVectorFilterExpressionConverter().convertExpression(filter);
        return "下推 SQL 谓词：\n  " + jsonpath
                + "\n\n完整 WHERE 片段：\n  embedding <=> ? < 阈值 AND " + jsonpath;
    }
}
