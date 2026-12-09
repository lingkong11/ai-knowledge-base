package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.service.ModelConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 模型配置状态（所有已登录用户可读）。
 *
 * 与 /api/admin/model-config 的区别：只返回问答页判断演示模式所需的脱敏字段，
 * 不暴露 API URL、模型名和密钥掩码，因此不套用 ADMIN 权限。
 */
@RestController
@RequestMapping("/api/model-config")
@RequiredArgsConstructor
public class ModelConfigStatusController {

    private final ModelConfigService configService;

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status() {
        return ResponseEntity.ok(ApiResponse.success(configService.toStatusVo(configService.current())));
    }
}
