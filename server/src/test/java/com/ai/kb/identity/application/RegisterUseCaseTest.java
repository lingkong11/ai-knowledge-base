package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserAccount;
import com.ai.kb.identity.domain.UserStore;
import com.ai.kb.identity.infrastructure.BcryptPasswordVerifier;
import com.ai.kb.shared.domain.BusinessConstants;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegisterUseCaseTest {

    private final Map<String, UserAccount> users = new HashMap<>();
    private final List<String> tenants = new ArrayList<>();
    private final UserStore userStore = new UserStore() {
        @Override
        public Optional<UserAccount> findByUsername(String username) {
            return Optional.ofNullable(users.get(username));
        }

        @Override
        public void save(UserAccount account) {
            users.put(account.username(), account);
        }
    };
    private final TenantStore tenantStore = tenants::add;
    private final PasswordVerifier verifier = new BcryptPasswordVerifier();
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
    private final RegisterUseCase useCase =
            new RegisterUseCase(userStore, tenantStore, verifier, issuer);

    @Test
    void validRegistrationCreatesTenantAdminAndToken() {
        RegisterUseCase.RegisterResult result =
                useCase.register(new RegisterCommand("alice", "Admin@123"));

        assertTrue(result.principal().tenantId().startsWith("t-"));
        assertEquals(TenantRole.ADMIN, result.principal().role());
        assertEquals("token-" + result.principal().tenantId() + "-ADMIN", result.token());
        assertEquals(1, tenants.size());
        UserAccount saved = users.get("alice");
        assertTrue(saved != null);
        assertEquals(result.principal().tenantId(), saved.tenantId());
        assertTrue(verifier.matches("Admin@123", saved.passwordHash()));
        assertFalse("Admin@123".equals(saved.passwordHash()));
    }

    @Test
    void duplicateUsernameRejected() {
        useCase.register(new RegisterCommand("alice", "Admin@123"));

        DuplicateUsernameException ex = assertThrows(DuplicateUsernameException.class,
                () -> useCase.register(new RegisterCommand("alice", "Admin@123")));
        assertEquals(BusinessConstants.ERR_USERNAME_EXISTS, ex.getMessage());
        assertEquals(1, tenants.size());
    }

    @Test
    void weakPasswordRejected() {
        assertThrows(RegistrationValidationException.class,
                () -> useCase.register(new RegisterCommand("alice", "short")));
        assertTrue(users.isEmpty());
        assertTrue(tenants.isEmpty());
    }

    @Test
    void invalidUsernameRejected() {
        assertThrows(RegistrationValidationException.class,
                () -> useCase.register(new RegisterCommand("a b", "Admin@123")));
        assertThrows(RegistrationValidationException.class,
                () -> useCase.register(new RegisterCommand("ab", "Admin@123")));
        assertTrue(users.isEmpty());
    }
}
