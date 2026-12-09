package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.dto.UpdateProfileRequest;
import com.ai.kb.dto.ChangePasswordRequest;
import com.ai.kb.entity.User;
import com.ai.kb.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户个人信息控制器
 *
 * 提供用户个人信息的查看和修改功能
 */
@Slf4j
@RestController
@RequestMapping("/api/profile")
@RequiredArgsConstructor
public class ProfileController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    /**
     * 获取当前用户信息
     *
     * GET /api/profile
     */
    @GetMapping
    public ApiResponse<Map<String, Object>> getProfile(@AuthenticationPrincipal User user) {
        log.info("[Profile Controller] GET /api/profile - user:{}", user.getUsername());

        // principal 由 JWT filter 从数据库加载，已是最新完整实体
        User fullUser = user;

        Map<String, Object> profile = new HashMap<>();
        profile.put("id", fullUser.getId());
        profile.put("username", fullUser.getUsername());
        profile.put("email", fullUser.getEmail());
        profile.put("role", fullUser.getRole());
        profile.put("status", fullUser.getStatus());
        profile.put("createdAt", fullUser.getCreatedAt());
        profile.put("lastLoginAt", fullUser.getLastLoginAt());

        return ApiResponse.success(profile);
    }

    /**
     * 更新个人信息
     *
     * PUT /api/profile
     */
    @PutMapping
    public ApiResponse<User> updateProfile(
            @AuthenticationPrincipal User user,
            @RequestBody UpdateProfileRequest request) {

        log.info("[Profile Controller] PUT /api/profile - user:{}", user.getUsername());

        User fullUser = requireCurrentUser(user);

        // 更新邮箱
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            // 检查邮箱是否被其他用户使用
            if (userRepository.findByEmail(request.getEmail()).filter(u -> !u.getId().equals(user.getId())).isPresent()) {
                throw new IllegalArgumentException("邮箱已被其他用户使用");
            }
            fullUser.setEmail(request.getEmail());
        }

        // 更新用户名
        if (request.getUsername() != null && !request.getUsername().isBlank()) {
            // 检查用户名是否被其他用户使用
            if (userRepository.findByUsername(request.getUsername()).filter(u -> !u.getId().equals(user.getId())).isPresent()) {
                throw new IllegalArgumentException("用户名已被其他用户使用");
            }
            fullUser.setUsername(request.getUsername());
        }

        User savedUser = userRepository.save(fullUser);
        log.info("✓ 用户信息更新成功: {}", savedUser.getUsername());

        return ApiResponse.success(savedUser);
    }

    /**
     * 修改密码
     *
     * PUT /api/profile/password
     */
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal User user,
            @RequestBody ChangePasswordRequest request) {

        log.info("[Profile Controller] PUT /api/profile/password - user:{}", user.getUsername());

        User fullUser = requireCurrentUser(user);

        // 验证旧密码
        if (!passwordEncoder.matches(request.getOldPassword(), fullUser.getPassword())) {
            throw new IllegalArgumentException("旧密码不正确");
        }

        // 验证新密码
        if (request.getNewPassword() == null || request.getNewPassword().length() < 6) {
            throw new IllegalArgumentException("新密码长度不能少于6位");
        }

        // 更新密码
        fullUser.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(fullUser);

        log.info("✓ 密码修改成功: {}", fullUser.getUsername());

        return ApiResponse.success(null);
    }

    /**
     * 获取用户统计数据
     *
     * GET /api/profile/stats
     */
    @GetMapping("/stats")
    public ApiResponse<Map<String, Object>> getUserStats(@AuthenticationPrincipal User user) {
        log.info("[Profile Controller] GET /api/profile/stats - user:{}", user.getUsername());

        Map<String, Object> stats = new HashMap<>();

        // TODO: 从相关 Service 获取统计数据
        // - 创建的知识库数量
        // - 上传的文档数量
        // - 问答次数
        // - 最近活动

        stats.put("knowledgeBaseCount", 0);
        stats.put("documentCount", 0);
        stats.put("chatCount", 0);
        stats.put("lastActivityAt", user.getLastLoginAt());

        return ApiResponse.success(stats);
    }

    /** 更新/密码操作需要数据库托管实体，统一在此加载。 */
    private User requireCurrentUser(User principal) {
        return userRepository.findById(principal.getId())
            .orElseThrow(() -> new RuntimeException("用户不存在"));
    }
}
