package com.ai.kb.dto;

import lombok.Data;

/**
 * 更新个人信息请求
 */
@Data
public class UpdateProfileRequest {
    private String username;
    private String email;
}
