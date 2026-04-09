package com.ai.kb.service;

import com.ai.kb.dto.StatisticsOverviewResponse;
import com.ai.kb.entity.ChatStatistics;
import com.ai.kb.repository.ChatStatisticsRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class StatisticsService {
    
    private final ChatStatisticsRepository statisticsRepository;
    
    public StatisticsService(ChatStatisticsRepository statisticsRepository) {
        this.statisticsRepository = statisticsRepository;
    }
    
    /**
     * 记录问答统计
     */
    public void recordChat(ChatStatistics stats) {
        statisticsRepository.save(stats);
    }
    
    /**
     * 获取统计概览
     */
    public StatisticsOverviewResponse getOverview(LocalDateTime start, LocalDateTime end) {
        // 基础统计
        Long totalQuestions = statisticsRepository.countByCreatedAtBetween(start, end);
        Long unansweredQuestions = statisticsRepository.countUnansweredByCreatedAtBetween(start, end);
        
        // 今日数据
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime todayEnd = LocalDate.now().atTime(LocalTime.MAX);
        Long todayQuestions = statisticsRepository.countByCreatedAtBetween(todayStart, todayEnd);
        
        // 本周数据
        LocalDateTime weekStart = LocalDate.now().minusDays(6).atStartOfDay();
        Long weekQuestions = statisticsRepository.countByCreatedAtBetween(weekStart, todayEnd);
        
        // 趋势数据（最近7天）
        List<StatisticsOverviewResponse.TrendData> trendData = getTrendData(start, end);
        
        // 高频问题 Top5
        List<StatisticsOverviewResponse.QuestionRank> topQuestions = getTopQuestions(start, end, 5);
        
        // 热门知识库 Top5
        List<StatisticsOverviewResponse.KnowledgeBaseRank> topKBs = getTopKnowledgeBases(start, end, 5);
        
        // 热门文档 Top5
        List<StatisticsOverviewResponse.DocumentRank> topDocs = getTopDocuments(start, end, 5);
        
        return new StatisticsOverviewResponse(
            totalQuestions,
            todayQuestions,
            weekQuestions,
            unansweredQuestions,
            null, // avgResponseTime 暂不计算
            null, // avgConfidence 暂不计算
            trendData,
            topQuestions,
            topKBs,
            topDocs
        );
    }
    
    /**
     * 获取趋势数据
     */
    private List<StatisticsOverviewResponse.TrendData> getTrendData(LocalDateTime start, LocalDateTime end) {
        List<Object[]> rawData = statisticsRepository.countByDay(start, end);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM-dd");
        
        return rawData.stream()
            .map(row -> new StatisticsOverviewResponse.TrendData(
                ((java.sql.Date) row[0]).toLocalDate().format(formatter),
                ((Number) row[1]).longValue()
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 获取高频问题
     */
    private List<StatisticsOverviewResponse.QuestionRank> getTopQuestions(
            LocalDateTime start, LocalDateTime end, int limit) {
        List<Object[]> rawData = statisticsRepository.findTopQuestions(start, end, limit);
        
        return rawData.stream()
            .map(row -> new StatisticsOverviewResponse.QuestionRank(
                (String) row[0],
                ((Number) row[1]).longValue()
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 获取热门知识库
     */
    private List<StatisticsOverviewResponse.KnowledgeBaseRank> getTopKnowledgeBases(
            LocalDateTime start, LocalDateTime end, int limit) {
        List<Object[]> rawData = statisticsRepository.findTopKnowledgeBases(start, end, limit);
        
        return rawData.stream()
            .map(row -> new StatisticsOverviewResponse.KnowledgeBaseRank(
                row[0] != null ? row[0].toString() : null,
                (String) row[1],
                ((Number) row[2]).longValue()
            ))
            .collect(Collectors.toList());
    }
    
    /**
     * 获取热门文档
     */
    private List<StatisticsOverviewResponse.DocumentRank> getTopDocuments(
            LocalDateTime start, LocalDateTime end, int limit) {
        // 由于 JSON 解析复杂，这里简化处理，返回空列表
        // 实际项目中可以使用更复杂的查询或应用层处理
        return new ArrayList<>();
    }
    
    /**
     * 获取未解答问题列表
     */
    public List<ChatStatistics> getUnansweredQuestions(LocalDateTime start, LocalDateTime end) {
        // 这里简化实现，实际应该添加分页和查询方法
        return statisticsRepository.findAll().stream()
            .filter(s -> s.getCreatedAt().isAfter(start) && s.getCreatedAt().isBefore(end))
            .filter(s -> Boolean.FALSE.equals(s.getIsAnswered()))
            .collect(Collectors.toList());
    }
}
