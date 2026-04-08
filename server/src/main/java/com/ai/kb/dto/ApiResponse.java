package com.ai.kb.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一 API 响应封装
 * 
 * 所有 Controller 返回统一格式：
 * - code: 0=成功，其他=错误码
 * - data: 响应数据
 * - message: 错误信息（成功时为null）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    /** 状态码：0=成功，其他=错误 */
    private int code;

    /** 响应数据 */
    private T data;

    /** 提示信息（错误时为错误描述） */
    private String message;

    // ═══════════════════════════════════════════════════════════════
    // 静态工厂方法
    // ═══════════════════════════════════════════════════════════════

    /** 成功响应（带数据） */
    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .code(0)
                .data(data)
                .build();
    }

    /** 成功响应（无数据） */
    public static <T> ApiResponse<T> success() {
        return ApiResponse.<T>builder()
                .code(0)
                .build();
    }

    /** 错误响应 */
    public static <T> ApiResponse<T> error(int code, String message) {
        return ApiResponse.<T>builder()
                .code(code)
                .message(message)
                .build();
    }

    /** 通用错误（400） */
    public static <T> ApiResponse<T> badRequest(String message) {
        return error(400, message);
    }

    /** 未授权（401） */
    public static <T> ApiResponse<T> unauthorized(String message) {
        return error(401, message);
    }

    /** 禁止访问（403） */
    public static <T> ApiResponse<T> forbidden(String message) {
        return error(403, message);
    }

    /** 资源未找到（404） */
    public static <T> ApiResponse<T> notFound(String message) {
        return error(404, message);
    }

    /** 服务器错误（500） */
    public static <T> ApiResponse<T> serverError(String message) {
        return error(500, message);
    }
}
