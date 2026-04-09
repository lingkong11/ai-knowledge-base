package com.ai.kb.dto;

import java.util.List;
import java.util.Map;

/**
 * 问答统计概览响应
 */
public record StatisticsOverviewResponse(
    // 总问答数
    Long totalQuestions,
    // 今日问答数
    Long todayQuestions,
    // 本周问答数
    Long weekQuestions,
    // 未解答问题数
    Long unansweredQuestions,
    // 平均响应时间（毫秒）
    Double avgResponseTime,
    // 平均置信度
    Double avgConfidence,
    // 7天趋势数据
    List<TrendData> trendData,
    // 高频问题 Top5
    List<QuestionRank> topQuestions,
    // 热门知识库 Top5
    List<KnowledgeBaseRank> topKnowledgeBases,
    // 热门文档 Top5
    List<DocumentRank> topDocuments
) {
    public record TrendData(String date, Long count) {}
    public record QuestionRank(String question, Long count) {}
    public record KnowledgeBaseRank(String kbId, String kbName, Long count) {}
    public record DocumentRank(String docId, String docName, Long count) {}
}
