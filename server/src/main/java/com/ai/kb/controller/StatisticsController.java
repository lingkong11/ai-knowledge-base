package com.ai.kb.controller;

import com.ai.kb.dto.StatisticsOverviewResponse;
import com.ai.kb.entity.ChatStatistics;
import com.ai.kb.service.StatisticsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {
    
    private final StatisticsService statisticsService;
    
    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }
    
    /**
     * 获取问答统计概览
     */
    @GetMapping("/overview")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<StatisticsOverviewResponse> getOverview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        
        // 默认查询最近30天
        if (start == null) {
            start = LocalDateTime.now().minusDays(30);
        }
        if (end == null) {
            end = LocalDateTime.now();
        }
        
        log.info("获取统计概览: {} ~ {}", start, end);
        StatisticsOverviewResponse overview = statisticsService.getOverview(start, end);
        return ResponseEntity.ok(overview);
    }
    
    /**
     * 获取未解答问题列表
     */
    @GetMapping("/unanswered")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<ChatStatistics>> getUnansweredQuestions(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        
        if (start == null) {
            start = LocalDateTime.now().minusDays(7);
        }
        if (end == null) {
            end = LocalDateTime.now();
        }
        
        log.info("获取未解答问题: {} ~ {}", start, end);
        List<ChatStatistics> unanswered = statisticsService.getUnansweredQuestions(start, end);
        return ResponseEntity.ok(unanswered);
    }
}
