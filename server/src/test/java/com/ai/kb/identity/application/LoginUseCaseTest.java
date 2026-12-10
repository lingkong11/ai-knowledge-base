package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserAccount;
import com.ai.kb.identity.domain.UserStore;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginUseCaseTest {

    private final UserStore store = username -> switch (username) {
        case "admin" -> Optional.of(new UserAccount("u1", "t1", "admin", "HASH", TenantRole.ADMIN, "ACTIVE"));
        case "member" -> Optional.of(new UserAccount("u2", "t1", "member", "HASH", TenantRole.MEMBER, "ACTIVE"));
        case "disabled" -> Optional.of(new UserAccount("u3", "t1", "disabled", "HASH", TenantRole.MEMBER, "DISABLED"));
        default -> Optional.empty();
    };
    private final PasswordVerifier verifier = (raw, hash) -> "ok".equals(raw);
    private final TokenIssuer issuer = new TokenIssuer() {
        @Override
        public String issue(AuthPrincipal principal) {
            return "token-" + principal.tenantId() + "-" + principal.role().name();
        }

        @Override
        public Optional<AuthPrincipal> parse(String token) {
            return Optional.empty();
        }
    };
    private final LoginUseCase useCase = new LoginUseCase(store, verifier, issuer);

    @Test
    void correctPasswordReturnsTokenAndPrincipal() {
        LoginUseCase.LoginResult result = useCase.login("admin", "ok");

        assertEquals("token-t1-ADMIN", result.token());
        assertEquals("u1", result.principal().userId());
        assertEquals("t1", result.principal().tenantId());
        assertEquals(TenantRole.ADMIN, result.principal().role());
    }

    @Test
    void wrongPasswordRejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> useCase.login("admin", "wrong"));
        assertEquals("用户名或口令错误", ex.getMessage());
    }

    @Test
    void unknownUserAndDisabledUserUseSameMessage() {
        String unknown = assertThrows(IllegalArgumentException.class,
                () -> useCase.login("ghost", "ok")).getMessage();
        String disabled = assertThrows(IllegalArgumentException.class,
                () -> useCase.login("disabled", "ok")).getMessage();
        assertEquals(unknown, disabled);
        assertTrue(unknown.contains("口令错误"));
    }
}
