package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.SqlAndParams;

import java.util.ArrayList;
import java.util.List;

/**
 * 生成带权限预过滤的 BM25 全文检索 SQL。查询词只进参数，不拼进 SQL 文本。
 */
public class Bm25SqlBuilder {

    public SqlAndParams build(FilterSpec spec, String queryText) {
        String tsquery = "websearch_to_tsquery('simple', ?)";
        StringBuilder sql = new StringBuilder("SELECT id, doc_id, tenant_id, kb_id, doc_type, content, ")
                .append("ts_rank(search_vector, ").append(tsquery).append(") AS score ")
                .append("FROM document_chunk WHERE search_vector @@ ").append(tsquery)
                .append(" AND tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(queryText);
        params.add(queryText);
        params.add(spec.tenantId());
        if (!spec.kbIds().isEmpty()) {
            sql.append(" AND kb_id = ANY(?::text[])");
            params.add(spec.kbIds());
        }
        if (!spec.docTypes().isEmpty()) {
            sql.append(" AND doc_type = ANY(?::text[])");
            params.add(spec.docTypes());
        }
        sql.append(" ORDER BY score DESC LIMIT ?");
        params.add(spec.topK());
        return new SqlAndParams(sql.toString(), List.copyOf(params));
    }
}
