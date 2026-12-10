package com.ai.kb.retrieval.domain;

import java.util.List;

/**
 * 可断言的 SQL 构建产物：SQL 文本与按占位符顺序绑定的参数。
 */
public record SqlAndParams(String sql, List<Object> params) {
}
