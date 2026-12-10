package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.TenantRole;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenIssuerTest {

    private static final byte[] SECRET = Base64.getEncoder().encodeToString(
            "kb-identity-test-secret-at-least-32-bytes-long".getBytes(StandardCharsets.UTF_8))
            .getBytes(StandardCharsets.UTF_8);

    private final JwtTokenIssuer issuer = new JwtTokenIssuer(SECRET, 7200000L);

    @Test
    void issuedTokenRoundTripsClaims() {
        AuthPrincipal principal = new AuthPrincipal("u1", "t1", "admin", TenantRole.ADMIN);
        String token = issuer.issue(principal);

        Optional<AuthPrincipal> parsed = issuer.parse(token);
        assertTrue(parsed.isPresent());
        assertEquals(principal, parsed.get());
    }

    @Test
    void expiredTokenRejected() {
        JwtTokenIssuer expired = new JwtTokenIssuer(SECRET, -1000L);
        String token = expired.issue(new AuthPrincipal("u2", "t1", "member", TenantRole.MEMBER));
        assertTrue(issuer.parse(token).isEmpty());
    }

    @Test
    void tamperedTokenRejected() {
        AuthPrincipal principal = new AuthPrincipal("u3", "t1", "member", TenantRole.MEMBER);
        String token = issuer.issue(principal);
        String tampered = token.substring(0, token.length() - 2) + "aa";
        assertTrue(issuer.parse(tampered).isEmpty());
    }

    @Test
    void missingTenantClaimRejected() {
        String token = issuer.issueRaw("u4", null, "member", TenantRole.MEMBER, new Date(System.currentTimeMillis() + 60000));
        assertTrue(issuer.parse(token).isEmpty());
    }
}
