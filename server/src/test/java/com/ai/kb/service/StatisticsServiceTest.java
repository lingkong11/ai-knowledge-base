package com.ai.kb.service;

import com.ai.kb.dto.StatisticsOverviewResponse;
import com.ai.kb.entity.ChatStatistics;
import com.ai.kb.repository.ChatStatisticsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 统计服务：概览聚合、趋势格式化、未解答过滤。 */
class StatisticsServiceTest {

    private ChatStatisticsRepository repo;
    private StatisticsService service;
    private final LocalDateTime start = LocalDate.of(2026, 12, 1).atStartOfDay();
    private final LocalDateTime end = LocalDate.of(2026, 12, 7).atTime(23, 59, 59);

    @BeforeEach
    void setUp() {
        repo = Mockito.mock(ChatStatisticsRepository.class);
        service = new StatisticsService(repo);
    }

    @Test
    void recordChatSavesToRepository() {
        ChatStatistics stats = new ChatStatistics();
        service.recordChat(stats);
        verify(repo).save(stats);
    }

    @Test
    void overviewAggregatesCountsAndRanks() {
        when(repo.countByCreatedAtBetween(any(), any())).thenReturn(100L, 80L, 90L);
        when(repo.countUnansweredByCreatedAtBetween(any(), any())).thenReturn(20L);
        when(repo.countByDay(start, end)).thenReturn(List.<Object[]>of(
                new Object[]{Date.valueOf("2026-12-01"), 10L}));
        when(repo.findTopQuestions(start, end, 5)).thenReturn(List.<Object[]>of(
                new Object[]{"什么是向量数据库？", 15L}));
        when(repo.findTopKnowledgeBases(start, end, 5)).thenReturn(List.<Object[]>of(
                new Object[]{UUID.randomUUID(), "产品手册", 8L},
                new Object[]{null, "未命名", 3L}));

        StatisticsOverviewResponse overview = service.getOverview(start, end);

        assertEquals(100L, overview.totalQuestions());
        assertEquals(20L, overview.unansweredQuestions());
        assertEquals(80L, overview.todayQuestions());
        assertEquals(90L, overview.weekQuestions());
        assertEquals(1, overview.trendData().size());
        assertEquals("12-01", overview.trendData().get(0).date());
        assertEquals(10L, overview.trendData().get(0).count());
        assertEquals(1, overview.topQuestions().size());
        assertEquals("什么是向量数据库？", overview.topQuestions().get(0).question());
        assertEquals(15L, overview.topQuestions().get(0).count());
        assertEquals(2, overview.topKnowledgeBases().size());
        assertEquals("产品手册", overview.topKnowledgeBases().get(0).kbName());
        assertTrue(overview.topDocuments().isEmpty());
    }

    @Test
    void overviewHandlesEmptyRepository() {
        when(repo.countByCreatedAtBetween(any(), any())).thenReturn(0L);
        when(repo.countUnansweredByCreatedAtBetween(any(), any())).thenReturn(0L);
        when(repo.countByDay(any(), any())).thenReturn(List.of());
        when(repo.findTopQuestions(any(), any(), anyInt())).thenReturn(List.of());
        when(repo.findTopKnowledgeBases(any(), any(), anyInt())).thenReturn(List.of());

        StatisticsOverviewResponse overview = service.getOverview(start, end);

        assertEquals(0L, overview.totalQuestions());
        assertTrue(overview.trendData().isEmpty());
        assertTrue(overview.topQuestions().isEmpty());
    }

    @Test
    void unansweredQuestionsFilteredByTimeAndFlag() {
        ChatStatistics answered = stats(start.plusDays(1), true);
        ChatStatistics unanswered = stats(start.plusDays(2), false);
        ChatStatistics outOfRange = stats(end.plusDays(1), false);
        ChatStatistics nullFlag = stats(start.plusDays(3), null);
        when(repo.findAll()).thenReturn(List.of(answered, unanswered, outOfRange, nullFlag));

        List<ChatStatistics> result = service.getUnansweredQuestions(start, end);

        assertEquals(1, result.size());
        assertSame(unanswered, result.get(0));
    }

    private ChatStatistics stats(LocalDateTime createdAt, Boolean answered) {
        ChatStatistics s = new ChatStatistics();
        s.setCreatedAt(createdAt);
        s.setIsAnswered(answered);
        return s;
    }
}
