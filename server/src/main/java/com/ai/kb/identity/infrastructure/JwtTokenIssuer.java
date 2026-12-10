package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

/**
 * HS256 令牌签发与解析。密钥字节数至少 32，不足时启动即失败。
 */
public class JwtTokenIssuer implements TokenIssuer {

    static final String CLAIM_TENANT_ID = "tenantId";
    static final String CLAIM_ROLE = "role";
    static final String CLAIM_USERNAME = "username";

    private final SecretKey secretKey;
    private final long expirationMs;

    public JwtTokenIssuer(byte[] secret, long expirationMs) {
        if (secret == null || secret.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET 至少需要 32 字节");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret);
        this.expirationMs = expirationMs;
    }

    @Override
    public String issue(AuthPrincipal principal) {
        return issueRaw(principal.userId(), principal.tenantId(), principal.username(),
                principal.role(), new Date(System.currentTimeMillis() + expirationMs));
    }

    String issueRaw(String userId, String tenantId, String username, TenantRole role, Date expiration) {
        var builder = Jwts.builder().subject(userId);
        if (tenantId != null && !tenantId.isBlank()) {
            builder.claim(CLAIM_TENANT_ID, tenantId);
        }
        if (username != null && !username.isBlank()) {
            builder.claim(CLAIM_USERNAME, username);
        }
        if (role != null) {
            builder.claim(CLAIM_ROLE, role.name());
        }
        return builder.issuedAt(new Date())
                .expiration(expiration)
                .signWith(secretKey)
                .compact();
    }

    @Override
    public Optional<AuthPrincipal> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String userId = claims.getSubject();
            String tenantId = claims.get(CLAIM_TENANT_ID, String.class);
            String username = claims.get(CLAIM_USERNAME, String.class);
            String roleName = claims.get(CLAIM_ROLE, String.class);
            if (userId == null || tenantId == null || roleName == null) {
                return Optional.empty();
            }
            TenantRole role = TenantRole.valueOf(roleName);
            return Optional.of(new AuthPrincipal(userId, tenantId,
                    username == null ? userId : username, role));
        } catch (JwtException | IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    static byte[] secretBytes(String raw) {
        if (raw == null || raw.isBlank()) {
            return ("kb-local-development-secret-must-be-replaced-" + "in-production").getBytes(StandardCharsets.UTF_8);
        }
        return raw.getBytes(StandardCharsets.UTF_8);
    }
}
