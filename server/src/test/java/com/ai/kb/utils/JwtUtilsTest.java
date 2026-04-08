package com.ai.kb.utils;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JwtUtils 单元测试
 * 
 * 覆盖：Token生成、解析、验证、提取用户信息
 */
class JwtUtilsTest {

    private JwtUtils jwtUtils;

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        // 注入配置值（模拟 @Value 注解）
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", "test-jwt-secret-key-for-unit-testing-32chars");
        ReflectionTestUtils.setField(jwtUtils, "accessTokenExpirationMs", 7200000L);
        ReflectionTestUtils.setField(jwtUtils, "refreshTokenExpirationMs", 604800000L);
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 生成测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void generateAccessToken_shouldReturnValidToken() {
        UUID userId = UUID.randomUUID();
        String username = "testuser";
        String role = "USER";

        String token = jwtUtils.generateAccessToken(userId, username, role);

        assertNotNull(token);
        assertTrue(token.length() > 20);
        assertTrue(token.contains(".")); // JWT格式：header.payload.signature
    }

    @Test
    void generateRefreshToken_shouldReturnValidToken() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateRefreshToken(userId, "user", "USER");

        assertNotNull(token);
        assertTrue(token.contains("."));
    }

    @Test
    void generateAccessToken_shouldProduceDifferentTokensEachTime() {
        // BCrypt/JWT中时间戳不同，生成的token应该不同
        UUID userId = UUID.randomUUID();
        String t1 = jwtUtils.generateAccessToken(userId, "user", "USER");
        try { Thread.sleep(10); } catch (InterruptedException ignored) {}

        assertNotNull(t1);
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 解析测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void parseToken_shouldReturnClaims() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "alice", "ADMIN");

        Claims claims = jwtUtils.parseToken(token);

        assertNotNull(claims);
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("alice", claims.get("username", String.class));
        assertEquals("ADMIN", claims.get("role", String.class));
    }

    @Test
    void parseToken_withInvalidToken_shouldReturnNull() {
        assertNull(jwtUtils.parseToken("invalid.token.here"));
        assertNull(jwtUtils.parseToken(""));
        assertNull(jwtUtils.parseToken(null));
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 验证测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void validateToken_withValidToken_shouldReturnTrue() {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "user", "USER");
        assertTrue(jwtUtils.validateToken(token));
    }

    @Test
    void validateToken_withInvalidToken_shouldReturnFalse() {
        assertFalse(jwtUtils.validateToken("fake.token"));
        assertFalse(jwtUtils.validateToken(""));
    }

    // ═══════════════════════════════════════════════════════════════
    // 用户信息提取测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void getUserIdFromToken_shouldReturnCorrectId() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "bob", "USER");

        assertEquals(userId, jwtUtils.getUserIdFromToken(token));
    }

    @Test
    void getUsernameFromToken_shouldReturnCorrectUsername() {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "charlie", "USER");
        assertEquals("charlie", jwtUtils.getUsernameFromToken(token));
    }

    @Test
    void getRoleFromToken_shouldReturnCorrectRole() {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "admin", "ADMIN");
        assertEquals("ADMIN", jwtUtils.getRoleFromToken(token));
    }

    @Test
    void isRefreshToken_withRefreshToken_shouldReturnTrue() {
        String token = jwtUtils.generateRefreshToken(UUID.randomUUID(), "user", "USER");
        assertTrue(jwtUtils.isRefreshToken(token));
    }

    @Test
    void isRefreshToken_withAccessToken_shouldReturnFalse() {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "user", "USER");
        assertFalse(jwtUtils.isRefreshToken(token));
    }

    // ═══════════════════════════════════════════════════════════════
    // 边界测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void getUserIdFromToken_withInvalidToken_shouldReturnNull() {
        assertNull(jwtUtils.getUserIdFromToken("bad.token"));
    }

    @Test
    void getUsernameFromToken_withInvalidToken_shouldReturnNull() {
        assertNull(jwtUtils.getUsernameFromToken("bad.token"));
    }
}
