package com.ai.kb.retrieval.domain;

/**
 * 把向量转成 pgvector 字面量，供 SQL 参数绑定；JDK-only，不依赖 JDBC。
 */
public final class VectorLiteral {

    private VectorLiteral() {
    }

    public static String from(float[] values) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(values[i]);
        }
        return builder.append(']').toString();
    }
}
