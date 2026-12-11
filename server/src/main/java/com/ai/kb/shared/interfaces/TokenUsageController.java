package com.ai.kb.shared.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.shared.domain.TokenUsageLog;
import com.ai.kb.shared.domain.TokenUsageStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

/**
 * 请求维度 token 用量查询：按 traceId 返回当前租户的记录。
 */
@RestController
@RequestMapping("/api/logs")
public class TokenUsageController {

    private final TokenUsageStore store;
    private final TenantResolver tenantResolver;

    public TokenUsageController(TokenUsageStore store, TenantResolver tenantResolver) {
        this.store = store;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping("/tokens")
    public List<TokenUsageDto> byTraceId(@RequestParam(required = false) String traceId) {
        if (traceId == null || traceId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "traceId 必填");
        }
        String tenantId = tenantResolver.principalOrNull() == null
                ? "" : tenantResolver.principalOrNull().tenantId();
        return store.findByTraceId(traceId, tenantId).stream().map(TokenUsageDto::from).toList();
    }

    public record TokenUsageDto(String traceId, int promptTokens, int completionTokens,
                                int totalTokens, boolean degraded, String reason, Instant createdAt) {
        public static TokenUsageDto from(TokenUsageLog log) {
            return new TokenUsageDto(log.traceId(), log.promptTokens(), log.completionTokens(),
                    log.totalTokens(), log.degraded(), log.reason(), log.createdAt());
        }
    }
}
