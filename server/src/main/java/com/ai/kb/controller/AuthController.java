package com.ai.kb.controller;

import com.ai.kb.dto.*;
import com.ai.kb.entity.User;
import com.ai.kb.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * 认证控制器
 * 
 * 提供用户注册、登录、Token刷新等认证相关接口。
 * 所有接口均可公开访问（SecurityConfig 中配置了白名单），
 * 但需要认证后才能访问用户信息的接口会由 Spring Security 自动拦截。
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    // ═══════════════════════════════════════════════════════════════
    // 公开接口（无需认证）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 用户注册
     * 
     * POST /api/auth/register
     * Body: { "username": "...", "password": "...", "email": "..." }
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request) {

        log.info("[Auth API] POST /api/auth/register - username: {}", request.getUsername());
        AuthResponse response = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * 用户登录
     * 
     * POST /api/auth/login
     * Body: { "username": "...", "password": "..." }
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request) {

        log.info("[Auth API] POST /api/auth/login - username: {}", request.getUsername());
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * 刷新 Access Token
     * 
     * POST /api/auth/refresh
     * Body: { "refreshToken": "..." }
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthResponse>> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request) {

        log.debug("[Auth API] POST /api/auth/refresh");
        AuthResponse response = authService.refreshToken(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    // ═══════════════════════════════════════════════════════════════
    // 需要认证的接口
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取当前登录用户信息
     * 
     * GET /api/auth/me
     * Header: Authorization: Bearer <accessToken>
     */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<AuthResponse.UserDTO>> getCurrentUser(
            @AuthenticationPrincipal User user) {

        log.debug("[Auth API] GET /api/auth/me - user: {}", user.getUsername());
        AuthResponse.UserDTO userDTO = authService.getCurrentUser(user.getId());
        return ResponseEntity.ok(ApiResponse.success(userDTO));
    }

    /**
     * 登出（前端删除Token即可，服务端无状态）
     * 
     * POST /api/auth/logout
     * Header: Authorization: Bearer <accessToken>
     * 
     * 说明：JWT无状态，服务端不维护Token黑名单。
     * 客户端只需删除本地存储的AccessToken和RefreshToken即可完成登出。
     * 如需服务端强制失效，可维护Token黑名单（v2.0增强功能）。
     */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @AuthenticationPrincipal User user) {

        log.info("[Auth API] POST /api/auth/logout - user: {}", user.getUsername());
        // JWT无状态，此处仅记录日志
        // 前端需清除localStorage中的token
        return ResponseEntity.ok(ApiResponse.success());
    }
}
