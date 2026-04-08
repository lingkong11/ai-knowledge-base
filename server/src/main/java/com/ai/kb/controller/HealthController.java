package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 健康检查控制器
 * 
 * 提供系统健康状态接口，用于：
 * - 运维监控
 * - Docker/K8s 存活探针（liveness probe）
 * - 负载均衡健康检查
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    /**
     * 健康检查接口
     * 
     * GET /api/health
     */
    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        Map<String, Object> info = new HashMap<>();
        info.put("status", "UP");
        info.put("service", "ai-knowledge-base");
        info.put("timestamp", LocalDateTime.now().toString());
        return ResponseEntity.ok(ApiResponse.success(info));
    }
}
