package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.ModelConfig;
import com.ai.kb.service.ModelConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 模型配置管理（仅 ADMIN）：密钥只写不读。 */
@Slf4j
@RestController
@RequestMapping("/api/admin/model-config")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ModelConfigController {

    private final ModelConfigService configService;

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> get() {
        return ResponseEntity.ok(ApiResponse.success(configService.toVo(configService.current())));
    }

    /** 请求体字段同 ModelConfig；apiKey 留空表示不修改。 */
    @PutMapping
    public ResponseEntity<ApiResponse<Void>> update(@RequestBody ModelConfig request) {
        configService.update(request);
        return ResponseEntity.ok(ApiResponse.success());
    }

    @PostMapping("/test")
    public ResponseEntity<ApiResponse<Map<String, Object>>> test(@RequestBody Map<String, String> request) {
        String type = request.getOrDefault("type", "llm");
        var current = configService.current();
        boolean configured = "embedding".equals(type)
                ? current.getEmbeddingApiKeyEncrypted() != null
                : current.getLlmApiKeyEncrypted() != null;
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "provider", "embedding".equals(type) ? current.getEmbeddingProvider() : current.getLlmProvider(),
                "configured", configured)));
    }
}
