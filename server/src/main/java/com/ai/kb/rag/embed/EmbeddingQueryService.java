package com.ai.kb.rag.embed;

import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.pgvector.PgVectorFilterExpressionConverter;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 真实向量版检索服务：把"编码 query → 构造过滤 → 数据库下推检索"封装成可复用逻辑。
 *
 * <p>Controller 只做 HTTP 参数解析，核心逻辑在这里，便于单测与复用。
 */
@Service
public class EmbeddingQueryService {

    private final PgVectorStore store;
    private final DashScopeEmbeddingModel queryEmbed;
    private final EmbeddingProperties props;

    public EmbeddingQueryService(
            @Qualifier("embedVectorStore") PgVectorStore store,
            @Qualifier("embedQueryEmbeddingModel") DashScopeEmbeddingModel queryEmbed,
            EmbeddingProperties props) {
        this.store = store;
        this.queryEmbed = queryEmbed;
        this.props = props;
    }

    /**
     * 带权限预过滤的检索。docType 留空则只按 tenant 过滤。
     * 关键：query 用 query textType 预编码，走 similaritySearch(float[], request) 重载，
     * 与入库的 document 编码处在同一向量空间。
     */
    public List<Document> search(String q, String tenantId, String docType) {
        Filter.Expression filter = buildFilter(tenantId, docType);
        float[] queryVector = queryEmbed.embed(q);
        SearchRequest request = SearchRequest.builder()
                .query(q)
                .topK(props.getTopK())
                .similarityThreshold(props.getSimilarityThreshold())
                .filterExpression(filter)
                .build();
        return store.similaritySearch(queryVector, request);
    }

    /** 危险对照：不加任何过滤，演示越权泄露。 */
    public List<Document> searchUnsafe(String q) {
        float[] queryVector = queryEmbed.embed(q);
        SearchRequest request = SearchRequest.builder()
                .query(q)
                .topK(props.getTopK())
                .similarityThreshold(props.getSimilarityThreshold())
                .build();
        return store.similaritySearch(queryVector, request);
    }

    /** 构造 Filter.Expression：docType 留空 → 只按 tenant；给了 → 双条件。 */
    private Filter.Expression buildFilter(String tenantId, String docType) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        if (tenantId == null || tenantId.isBlank()) {
            if (docType == null || docType.isBlank()) {
                return null;   // 都不给 = 无过滤
            }
            return b.eq("doc_type", docType).build();
        }
        if (docType == null || docType.isBlank()) {
            return b.eq("tenant_id", tenantId).build();
        }
        return b.and(b.eq("tenant_id", tenantId), b.eq("doc_type", docType)).build();
    }

    /** 教学端点：把 Filter 下推后的 jsonpath 谓词打印出来，证明过滤在数据库层、距离计算前生效。 */
    public String filterSql(String tenantId, String docType) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        Filter.Expression filter = b.and(
                b.eq("tenant_id", tenantId),
                b.eq("doc_type", docType)).build();
        String jsonpath = new PgVectorFilterExpressionConverter().convertExpression(filter);
        return "下推 SQL 谓词：\n  " + jsonpath
                + "\n\n完整 WHERE 片段：\n  embedding <=> ? < 阈值 AND " + jsonpath;
    }

    /** 配置探针：回显当前生效的关键配置（Key 脱敏），确认"配置完善"肉眼可见。 */
    public String configInfo() {
        String key = props.getApiKey();
        String keyMask = (key == null || key.length() < 8)
                ? "***" : key.substring(0, 4) + "***" + key.substring(key.length() - 4);
        return String.format(
                "api-url      : %s%n" +
                "api-key      : %s%n" +
                "model        : %s%n" +
                "dimensions   : %d%n" +
                "sendDimensions: %s%n" +
                "doc/query tt : %s / %s%n" +
                "vector-table : %s%n" +
                "id-type      : %s%n" +
                "topK/threshold: %d / %.2f%n" +
                "chunk size/overlap/min: %d / %d / %d%n" +
                "seed-on-start: %s (seed docs=%d)",
                props.getApiUrl(), keyMask, props.getModel(), props.getDimensions(),
                props.isSendDimensions(), props.getDocTextType(), props.getQueryTextType(),
                props.getVectorTable(), props.getIdType(), props.getTopK(), props.getSimilarityThreshold(),
                props.getChunkSize(), props.getChunkOverlap(), props.getMinChunkSizeChars(),
                props.isSeedOnStart(), props.getSeedDocs().size());
    }

    /** 格式命中列表（复用于两个 Controller 端点）。 */
    public String formatHits(List<Document> hits) {
        StringBuilder sb = new StringBuilder();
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
}
