package com.ai.kb.config;

import com.ai.kb.dto.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.stream.Collectors;

/**
 * 全局异常处理器
 * 
 * 统一捕获所有 Controller 抛出的异常，转换为标准 JSON 响应。
 * 所有错误响应格式：{ code, message, data: null }
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // ═══════════════════════════════════════════════════════════════
    // 认证/授权异常
    // ═══════════════════════════════════════════════════════════════

    /**
     * 未登录（AuthenticationException）
     * 返回 401 Unauthorized
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationException(
            AuthenticationException e) {
        log.warn("[GlobalException] 认证失败: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.unauthorized("请先登录"));
    }

    /**
     * 无权限访问（AccessDeniedException）
     * 返回 403 Forbidden
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDeniedException(
            AccessDeniedException e) {
        log.warn("[GlobalException] 无权限访问: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.forbidden("无权限执行此操作"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 业务异常（RuntimeException 子类型）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 业务逻辑异常（自定义 RuntimeException）
     * 返回 400 Bad Request
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiResponse<Void>> handleRuntimeException(RuntimeException e) {
        String message = e.getMessage();
        
        // 根据错误消息判断类型（简单分类）
        if (message != null) {
            if (message.contains("不存在") || message.contains("未找到")) {
                log.warn("[GlobalException] 资源不存在: {}", message);
                return ResponseEntity
                        .status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.notFound(message));
            }
            if (message.contains("已存在") || message.contains("重复")) {
                log.warn("[GlobalException] 资源冲突: {}", message);
                return ResponseEntity
                        .status(HttpStatus.CONFLICT)
                        .body(ApiResponse.error(409, message));
            }
            if (message.contains("Token") || message.contains("认证") || message.contains("登录")) {
                log.warn("[GlobalException] Token/认证异常: {}", message);
                return ResponseEntity
                        .status(HttpStatus.UNAUTHORIZED)
                        .body(ApiResponse.unauthorized(message));
            }
            if (message.contains("权限") || message.contains("无权限")) {
                log.warn("[GlobalException] 权限异常: {}", message);
                return ResponseEntity
                        .status(HttpStatus.FORBIDDEN)
                        .body(ApiResponse.forbidden(message));
            }
        }

        // 通用业务异常
        log.warn("[GlobalException] 业务异常: {}", message);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.badRequest(message != null ? message : "操作失败"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 参数校验异常
    // ═══════════════════════════════════════════════════════════════

    /**
     * 请求体参数校验失败（@Valid 注解触发的异常）
     * 返回 400 Bad Request，错误信息包含每个字段的具体错误
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationException(
            MethodArgumentNotValidException e) {
        String errorMessage = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        log.warn("[GlobalException] 参数校验失败: {}", errorMessage);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.badRequest(errorMessage));
    }

    /**
     * 路径变量/查询参数校验失败
     * 返回 400 Bad Request
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(
            ConstraintViolationException e) {
        String errorMessage = e.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        log.warn("[GlobalException] 参数约束违反: {}", errorMessage);
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.badRequest(errorMessage));
    }

    // ═══════════════════════════════════════════════════════════════
    // 文件上传异常
    // ═══════════════════════════════════════════════════════════════

    /**
     * 文件大小超出限制
     * 返回 400 Bad Request
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(
            MaxUploadSizeExceededException e) {
        log.warn("[GlobalException] 文件大小超出限制: {}", e.getMessage());
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.badRequest("文件大小超出限制，最大支持100MB"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 兜底异常
    // ═══════════════════════════════════════════════════════════════

    /**
     * 所有未捕获的异常（兜底）
     * 返回 500 Internal Server Error
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleException(Exception e) {
        // 记录完整堆栈（便于排查）
        log.error("[GlobalException] 未捕获异常", e);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.serverError("服务器内部错误，请稍后重试"));
    }
}
