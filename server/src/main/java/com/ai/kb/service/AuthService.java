package com.ai.kb.service;

import com.ai.kb.dto.*;
import com.ai.kb.entity.User;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 认证服务
 * 
 * 核心职责：
 * - 用户注册（用户名/邮箱唯一性检查 + BCrypt密码加密）
 * - 用户登录（密码校验 + JWT生成）
 * - Token刷新（Refresh Token换发Access Token）
 * - 获取当前用户信息
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    /** Access Token 有效期（毫秒，从配置注入） */
    @Value("${jwt.expiration-ms:7200000}")
    private long accessTokenExpirationMs;

    // ═══════════════════════════════════════════════════════════════
    // 注册
    // ═══════════════════════════════════════════════════════════════

    /**
     * 用户注册
     *
     * 流程：检查重复 → 密码加密 → 创建用户 → 生成Token → 返回响应
     *
     * @param request 注册请求（用户名/邮箱/密码）
     * @return 认证响应（Token + 用户信息）
     * @throws RuntimeException 注册失败（用户名重复/邮箱重复）
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        log.info("[Auth] 用户注册请求，username: {}", request.getUsername());

        // 1. 检查用户名是否已存在
        if (userRepository.existsByUsername(request.getUsername())) {
            log.warn("[Auth] 注册失败：用户名已存在，username: {}", request.getUsername());
            throw new RuntimeException("用户名已存在");
        }

        // 2. 检查邮箱是否已存在
        if (userRepository.existsByEmail(request.getEmail())) {
            log.warn("[Auth] 注册失败：邮箱已存在，email: {}", request.getEmail());
            throw new RuntimeException("邮箱已被注册");
        }

        // 3. 创建用户
        User user = new User();
        user.setUsername(request.getUsername());
        // BCrypt 加密：同一密码每次哈希结果不同（内置盐值）
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setEmail(request.getEmail());
        user.setRole(User.Role.USER);  // 默认普通用户
        user.setStatus(User.Status.ENABLED);

        user = userRepository.save(user);
        log.info("[Auth] 用户创建成功，id: {}，username: {}", user.getId(), user.getUsername());

        // 4. 生成 Token
        return buildAuthResponse(user);
    }

    // ═══════════════════════════════════════════════════════════════
    // 登录
    // ═══════════════════════════════════════════════════════════════

    /**
     * 用户登录
     *
     * 流程：查询用户 → 密码校验 → 更新最后登录时间 → 生成Token → 返回响应
     *
     * @param request 登录请求（用户名/密码）
     * @return 认证响应（Token + 用户信息）
     * @throws RuntimeException 登录失败（用户不存在/密码错误/账号已禁用）
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        log.info("[Auth] 用户登录请求，username: {}", request.getUsername());

        // 1. 查询用户
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> {
                    log.warn("[Auth] 登录失败：用户不存在，username: {}", request.getUsername());
                    return new RuntimeException("用户名或密码错误");
                });

        // 2. 检查账号状态
        if (user.getStatus() == User.Status.DISABLED) {
            log.warn("[Auth] 登录失败：账号已禁用，userId: {}", user.getId());
            throw new RuntimeException("账号已被禁用，请联系管理员");
        }

        // 3. 校验密码
        // BCrypt.checkpw(明文密码, 加密密码) 自动比较含盐哈希
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.warn("[Auth] 登录失败：密码错误，username: {}", request.getUsername());
            throw new RuntimeException("用户名或密码错误");
        }

        // 4. 更新最后登录时间
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        log.info("[Auth] 登录成功，userId: {}，username: {}", user.getId(), user.getUsername());

        // 5. 生成 Token
        return buildAuthResponse(user);
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 刷新
    // ═══════════════════════════════════════════════════════════════

    /**
     * 刷新 Access Token
     *
     * 使用 Refresh Token 换发新的 Access Token
     *
     * @param refreshToken 刷新令牌
     * @return 新的认证响应
     * @throws RuntimeException 刷新失败（Token无效/非Refresh类型）
     */
    public AuthResponse refreshToken(String refreshToken) {
        log.debug("[Auth] Token刷新请求");

        // 1. 验证 Refresh Token
        if (!jwtUtils.validateToken(refreshToken)) {
            throw new RuntimeException("Refresh Token无效或已过期");
        }

        // 2. 确认是 Refresh Token 类型
        if (!jwtUtils.isRefreshToken(refreshToken)) {
            throw new RuntimeException("无效的Token类型，请使用Refresh Token");
        }

        // 3. 提取用户ID并查询
        var userId = jwtUtils.getUserIdFromToken(refreshToken);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));

        // 4. 检查账号状态
        if (user.getStatus() == User.Status.DISABLED) {
            throw new RuntimeException("账号已被禁用");
        }

        log.debug("[Auth] Token刷新成功，userId: {}", userId);

        // 5. 生成新 Token
        return buildAuthResponse(user);
    }

    // ═══════════════════════════════════════════════════════════════
    // 当前用户
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取当前用户信息
     *
     * @param userId 当前登录用户ID（从 SecurityContext 中获取）
     * @return 用户公开信息
     */
    public AuthResponse.UserDTO getCurrentUser(java.util.UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
        return toUserDTO(user);
    }

    // ═══════════════════════════════════════════════════════════════
    // 内部工具
    // ═══════════════════════════════════════════════════════════════

    /**
     * 构建认证响应（生成双Token）
     */
    private AuthResponse buildAuthResponse(User user) {
        String accessToken = jwtUtils.generateAccessToken(
                user.getId(), user.getUsername(), user.getRole().name());
        String refreshToken = jwtUtils.generateRefreshToken(
                user.getId(), user.getUsername(), user.getRole().name());

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpirationMs / 1000)  // 转为秒
                .user(toUserDTO(user))
                .build();
    }

    /**
     * 将 User 实体转为 UserDTO（脱敏）
     */
    private AuthResponse.UserDTO toUserDTO(User user) {
        return AuthResponse.UserDTO.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole().name())
                .build();
    }
}
