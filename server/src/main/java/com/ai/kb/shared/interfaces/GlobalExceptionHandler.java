package com.ai.kb.shared.interfaces;

import com.ai.kb.modelgateway.application.LlmRejectedException;
import com.ai.kb.shared.domain.DegradeReason;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * 只接管 LlmRejectedException：各 Controller 已有参数校验 handler，
 * 全局 advice 若扩大范围会吞掉它们既有的 400 语义。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(LlmRejectedException.class)
    public ResponseEntity<Map<String, String>> handle(LlmRejectedException exception) {
        HttpStatus status = exception.reason() == DegradeReason.RATE_LIMITED
                ? HttpStatus.TOO_MANY_REQUESTS
                : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(Map.of("error", exception.reason().name()));
    }
}
