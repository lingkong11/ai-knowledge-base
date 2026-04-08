package com.ai.kb.utils;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 工具类
 * 
 * 功能：
 * - 生成 Access Token（短期，2小时）
 * - 生成 Refresh Token（长期，7天）
 * - 解析 Token 获取用户信息
 * - 验证 Token 有效性
 * 
 * 注意：SecretKey 从配置读取，生产环境务必替换为强密钥
 */
@Slf4j
@Component
public class JwtUtils {

    /** JWT 签名密钥（从配置注入） */
    @Value("${jwt.secret}")
    private String jwtSecret;

    /** Access Token 有效期（毫秒，默认2小时） */
    @Value("${jwt.expiration-ms:7200000}")
    private long accessTokenExpirationMs;

    /** Refresh Token 有效期（毫秒，默认7天） */
    @Value("${jwt.refresh-expiration-ms:604800000}")
    private long refreshTokenExpirationMs;

    /** Token 类型（用于区分 Access/Refresh） */
    private static final String ACCESS_TOKEN_TYPE = "access";
    private static final String REFRESH_TOKEN_TYPE = "refresh";

    // ═══════════════════════════════════════════════════════════════
    // Token 生成
    // ═══════════════════════════════════════════════════════════════

    /**
     * 生成 Access Token（短期，用户日常访问）
     *
     * @param userId   用户ID
     * @param username 用户名
     * @param role     用户角色
     * @return JWT 字符串
     */
    public String generateAccessToken(UUID userId, String username, String role) {
        return buildToken(userId, username, role, ACCESS_TOKEN_TYPE, accessTokenExpirationMs);
    }

    /**
     * 生成 Refresh Token（长期，用于 Token 过期后换取新 Token）
     *
     * @param userId   用户ID
     * @param username 用户名
     * @param role     用户角色
     * @return JWT 字符串
     */
    public String generateRefreshToken(UUID userId, String username, String role) {
        return buildToken(userId, username, role, REFRESH_TOKEN_TYPE, refreshTokenExpirationMs);
    }

    /**
     * 构建 Token 的核心方法
     */
    private String buildToken(UUID userId, String username, String role,
                               String tokenType, long expirationMs) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())              // JWT ID（唯一标识）
                .subject(userId.toString())                     // 用户ID作为subject
                .claim("username", username)                   // 用户名
                .claim("role", role)                          // 角色
                .claim("type", tokenType)                     // Token类型
                .issuedAt(now)                                // 签发时间
                .expiration(expiration)                      // 过期时间
                .signWith(getSigningKey(), Jwts.SIG.HS256)  // HS256签名
                .compact();
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 解析与验证
    // ═══════════════════════════════════════════════════════════════

    /**
     * 解析 Token，获取 Claims（包含用户信息）
     * 
     * @param token JWT 字符串
     * @return Claims 对象（失败返回 null）
     */
    public Claims parseToken(String token) {
        // JJWT 0.12 对 null/空字符串直接抛 IllegalArgumentException
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            log.warn("[JWT] Token已过期: {}", e.getMessage());
        } catch (MalformedJwtException e) {
            log.warn("[JWT] Token格式错误: {}", e.getMessage());
        } catch (JwtException e) {
            log.warn("[JWT] Token验证失败: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.warn("[JWT] Token无效: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 验证 Token 是否有效（未过期 + 格式正确）
     *
     * @param token JWT 字符串
     * @return true=有效
     */
    public boolean validateToken(String token) {
        return parseToken(token) != null;
    }

    /**
     * 从 Token 中提取用户ID
     *
     * @param token JWT 字符串
     * @return 用户UUID
     */
    public UUID getUserIdFromToken(String token) {
        Claims claims = parseToken(token);
        if (claims == null) return null;
        return UUID.fromString(claims.getSubject());
    }

    /**
     * 从 Token 中提取用户名
     *
     * @param token JWT 字符串
     * @return 用户名
     */
    public String getUsernameFromToken(String token) {
        Claims claims = parseToken(token);
        if (claims == null) return null;
        return claims.get("username", String.class);
    }

    /**
     * 从 Token 中提取角色
     *
     * @param token JWT 字符串
     * @return 角色字符串
     */
    public String getRoleFromToken(String token) {
        Claims claims = parseToken(token);
        if (claims == null) return null;
        return claims.get("role", String.class);
    }

    /**
     * 判断是否为 Refresh Token
     *
     * @param token JWT 字符串
     * @return true=Refresh Token
     */
    public boolean isRefreshToken(String token) {
        Claims claims = parseToken(token);
        if (claims == null) return false;
        String type = claims.get("type", String.class);
        return REFRESH_TOKEN_TYPE.equals(type);
    }

    // ═══════════════════════════════════════════════════════════════
    // 内部工具
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取签名密钥（从配置的 secret 生成）
     * 确保密钥长度 ≥ 256bit（HS256要求）
     */
    private SecretKey getSigningKey() {
        // 密钥不足256bit时补足（开发环境友好）
        String paddedSecret = jwtSecret;
        while (paddedSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            paddedSecret = paddedSecret + paddedSecret;
        }
        return Keys.hmacShaKeyFor(paddedSecret.getBytes(StandardCharsets.UTF_8));
    }
}
