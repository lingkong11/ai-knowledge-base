package com.ai.kb.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * 认证响应 DTO
 * 
 * 包含 Access Token 和 Refresh Token，
 * 客户端应安全存储 Refresh Token 用于换发 Access Token
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {

    /** 访问令牌（短期，2小时） */
    private String accessToken;

    /** 刷新令牌（长期，7天） */
    private String refreshToken;

    /** 令牌类型 */
    private String tokenType;

    /** 过期时间（秒） */
    private long expiresIn;

    /** 用户信息 */
    private UserDTO user;

    /**
     * 用户信息 DTO（不暴露敏感字段）
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserDTO {
        private UUID id;
        private String username;
        private String email;
        private String role;
    }
}
