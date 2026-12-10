package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.SqlAndParams;

import java.util.ArrayList;
import java.util.List;

/**
 * 生成带权限预过滤的向量检索 SQL。用户输入只进参数列表，不拼进 SQL 文本。
 */
public class PgVectorSqlBuilder {

    public SqlAndParams build(FilterSpec spec, String queryVectorLiteral) {
        StringBuilder sql = new StringBuilder("SELECT id, doc_id, tenant_id, kb_id, doc_type, content, ")
                .append("1 - (embedding <=> ?::vector) AS score FROM document_chunk WHERE tenant_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(queryVectorLiteral);
        params.add(spec.tenantId());
        if (!spec.kbIds().isEmpty()) {
            sql.append(" AND kb_id = ANY(?::text[])");
            params.add(spec.kbIds());
        }
        if (!spec.docTypes().isEmpty()) {
            sql.append(" AND doc_type = ANY(?::text[])");
            params.add(spec.docTypes());
        }
        sql.append(" ORDER BY embedding <=> ?::vector LIMIT ?");
        params.add(queryVectorLiteral);
        params.add(spec.topK());
        return new SqlAndParams(sql.toString(), List.copyOf(params));
    }
}
