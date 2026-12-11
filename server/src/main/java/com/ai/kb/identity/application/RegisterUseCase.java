package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserAccount;
import com.ai.kb.identity.domain.UserStore;
import com.ai.kb.shared.domain.BusinessConstants;

import java.util.UUID;

public class RegisterUseCase {

    private final UserStore userStore;
    private final TenantStore tenantStore;
    private final PasswordVerifier passwordVerifier;
    private final TokenIssuer tokenIssuer;

    public RegisterUseCase(UserStore userStore, TenantStore tenantStore,
                           PasswordVerifier passwordVerifier, TokenIssuer tokenIssuer) {
        this.userStore = userStore;
        this.tenantStore = tenantStore;
        this.passwordVerifier = passwordVerifier;
        this.tokenIssuer = tokenIssuer;
    }

    public RegisterResult register(RegisterCommand command) {
        String username = command == null ? null : command.username();
        String password = command == null ? null : command.password();
        if (username == null || !username.matches("[A-Za-z0-9_]{3,32}")) {
            throw new RegistrationValidationException(BusinessConstants.ERR_INVALID_USERNAME);
        }
        if (password == null || password.length() < 8) {
            throw new RegistrationValidationException(BusinessConstants.ERR_WEAK_PASSWORD);
        }
        if (userStore.existsByUsername(username)) {
            throw new DuplicateUsernameException(BusinessConstants.ERR_USERNAME_EXISTS);
        }
        String tenantId = "t-" + UUID.randomUUID().toString().replace("-", "");
        String userId = "u-" + UUID.randomUUID().toString().replace("-", "");
        tenantStore.save(tenantId);
        userStore.save(new UserAccount(userId, tenantId, username,
                passwordVerifier.encode(password), TenantRole.ADMIN, "ACTIVE"));
        AuthPrincipal principal = new AuthPrincipal(userId, tenantId, username, TenantRole.ADMIN);
        return new RegisterResult(tokenIssuer.issue(principal), principal);
    }

    public record RegisterResult(String token, AuthPrincipal principal) {
    }
}
