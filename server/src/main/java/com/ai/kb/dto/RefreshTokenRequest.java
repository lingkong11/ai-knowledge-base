package com.ai.kb.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 刷新 Token 请求 DTO
 */
@Data
public class RefreshTokenRequest {

    @NotBlank(message = "Refresh Token不能为空")
    private String refreshToken;
}
