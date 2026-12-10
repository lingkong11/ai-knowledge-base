package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserAccount;
import com.ai.kb.identity.domain.UserStore;

/**
 * 登录用例：校验口令后签发令牌。用户不存在、口令错误、账号禁用返回同一错误。
 */
public class LoginUseCase {

    public static final String BAD_CREDENTIALS = "用户名或口令错误";
    private static final String ACTIVE = "ACTIVE";

    private final UserStore userStore;
    private final PasswordVerifier passwordVerifier;
    private final TokenIssuer tokenIssuer;

    public LoginUseCase(UserStore userStore, PasswordVerifier passwordVerifier, TokenIssuer tokenIssuer) {
        this.userStore = userStore;
        this.passwordVerifier = passwordVerifier;
        this.tokenIssuer = tokenIssuer;
    }

    public LoginResult login(String username, String password) {
        UserAccount account = (username == null || password == null)
                ? null : userStore.findByUsername(username).orElse(null);
        if (account == null || !ACTIVE.equals(account.status())
                || !passwordVerifier.matches(password, account.passwordHash())) {
            throw new IllegalArgumentException(BAD_CREDENTIALS);
        }
        AuthPrincipal principal = new AuthPrincipal(account.userId(), account.tenantId(),
                account.username(), account.role() == null ? TenantRole.MEMBER : account.role());
        return new LoginResult(tokenIssuer.issue(principal), principal);
    }

    public record LoginResult(String token, AuthPrincipal principal) {
    }
}
