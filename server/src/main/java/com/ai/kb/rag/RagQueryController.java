package com.ai.kb.rag;


import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/rag")
public class RagQueryController {

    private final SimpleVectorStore store;

    // 用构造器注入 store（见 Step 5 的 Bean 配置）
    public RagQueryController(SimpleVectorStore store) {
        this.store = store;
    }

    @GetMapping("/search")
    public String search(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q,
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "PUBLIC") String docType) {

        StringBuilder sb = new StringBuilder();
        FilterExpressionBuilder b = new FilterExpressionBuilder();

        // ★ 权限预过滤：租户 + 文档类型双维度，先于向量检索生效
        Filter.Expression filter = b.and(
                b.eq("tenant_id", tenantId),
                b.eq("doc_type", docType)).build();

        SearchRequest request = SearchRequest.builder()
                .query(q)
                .topK(5)
                .filterExpression(filter)   // 关键：把过滤条件挂进检索请求
                .build();

        List<Document> hits = store.similaritySearch(request);
        sb.append("查询：").append(q)
                .append(" | 权限范围：tenant=").append(tenantId)
                .append(", type=").append(docType).append("\n");
        for (Document d : hits) {
            sb.append(String.format("  %s score=%.4f doc_id=%s :: %s%n",
                    d.getId(), d.getScore(), d.getMetadata().get("doc_id"),
                    d.getText().replace("\n", " ")));
        }
        return sb.toString();
    }

    /** 危险对照：故意不加过滤，用来演示越权泄露 */
    @GetMapping("/search-unsafe")
    public String searchUnsafe(@RequestParam(defaultValue = "一线城市住宿费能报多少？") String q) {
        List<Document> hits = store.similaritySearch(
                SearchRequest.builder().query(q).topK(5).build());  // 无 filter = 全放行
        StringBuilder sb = new StringBuilder("【无过滤·危险】所有租户/所有类型都会返回：\n");
        for (Document d : hits) {
            sb.append(String.format("  tenant=%s type=%s :: %s%n",
                    d.getMetadata().get("tenant_id"), d.getMetadata().get("doc_type"),
                    d.getText().replace("\n", " ")));
        }
        return sb.toString();
    }
}
