package com.ai.kb.utils;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** JWT 生成/解析/校验全链路：安全核心，纯逻辑无外部依赖。 */
class JwtUtilsTest {

    private JwtUtils jwtUtils;
    private static final String SECRET = "test-jwt-secret-key-that-is-long-enough-for-hs256-algorithm";

    @BeforeEach
    void setUp() {
        jwtUtils = new JwtUtils();
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(jwtUtils, "accessTokenExpirationMs", 7_200_000L);
        ReflectionTestUtils.setField(jwtUtils, "refreshTokenExpirationMs", 604_800_000L);
    }

    @Test
    void accessTokenRoundTripPreservesClaims() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "alice", "USER");

        assertTrue(jwtUtils.validateToken(token));
        assertEquals(userId, jwtUtils.getUserIdFromToken(token));
        assertEquals("alice", jwtUtils.getUsernameFromToken(token));
        assertEquals("USER", jwtUtils.getRoleFromToken(token));
        assertFalse(jwtUtils.isRefreshToken(token));
    }

    @Test
    void refreshTokenIsIdentifiedAndNotConfusedWithAccess() {
        String token = jwtUtils.generateRefreshToken(UUID.randomUUID(), "bob", "ADMIN");

        assertTrue(jwtUtils.isRefreshToken(token));
        assertEquals("ADMIN", jwtUtils.getRoleFromToken(token));
    }

    @Test
    void parseTokenReturnsNullForBlankAndNull() {
        assertNull(jwtUtils.parseToken(null));
        assertNull(jwtUtils.parseToken(""));
        assertNull(jwtUtils.parseToken("   "));
    }

    @Test
    void parseTokenReturnsNullForMalformedToken() {
        assertNull(jwtUtils.parseToken("not-a-jwt"));
        assertNull(jwtUtils.parseToken("a.b.c"));
    }

    @Test
    void parseTokenReturnsNullForWrongSignature() {
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "alice", "USER");
        JwtUtils other = new JwtUtils();
        ReflectionTestUtils.setField(other, "jwtSecret", "a-completely-different-secret-key-for-hs256-signing");
        assertFalse(other.validateToken(token));
        assertNull(other.parseToken(token));
    }

    @Test
    void expiredTokenIsRejected() {
        ReflectionTestUtils.setField(jwtUtils, "accessTokenExpirationMs", -1000L);
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "alice", "USER");
        assertFalse(jwtUtils.validateToken(token));
        assertNull(jwtUtils.parseToken(token));
    }

    @Test
    void gettersReturnNullForInvalidToken() {
        assertNull(jwtUtils.getUserIdFromToken("bad"));
        assertNull(jwtUtils.getUsernameFromToken("bad"));
        assertNull(jwtUtils.getRoleFromToken("bad"));
        assertFalse(jwtUtils.isRefreshToken("bad"));
    }

    @Test
    void shortSecretIsPaddedToMeetHs256Requirement() {
        ReflectionTestUtils.setField(jwtUtils, "jwtSecret", "short");
        String token = jwtUtils.generateAccessToken(UUID.randomUUID(), "alice", "USER");
        assertTrue(jwtUtils.validateToken(token));
    }

    @Test
    void claimsContainIssuedAtAndExpiration() {
        UUID userId = UUID.randomUUID();
        String token = jwtUtils.generateAccessToken(userId, "alice", "USER");
        Claims claims = jwtUtils.parseToken(token);
        assertNotNull(claims);
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getExpiration());
        assertTrue(claims.getExpiration().after(claims.getIssuedAt()));
        assertNotNull(claims.getId());
    }
}
