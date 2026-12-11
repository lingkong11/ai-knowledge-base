package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.application.LoginUseCase;
import com.ai.kb.identity.application.RegisterUseCase;
import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.identity.application.TenantStore;
import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.PrincipalProvider;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

@Configuration
public class IdentityConfig {

    @Bean
    public UserStore userStore(JdbcTemplate jdbc) {
        return new JdbcUserStore(jdbc);
    }

    @Bean
    public PasswordVerifier passwordVerifier() {
        return new BcryptPasswordVerifier();
    }

    @Bean
    public TokenIssuer tokenIssuer(@Value("${jwt.secret:}") String secret,
                                   @Value("${jwt.expiration-ms:7200000}") long expirationMs) {
        return new JwtTokenIssuer(JwtTokenIssuer.secretBytes(secret), expirationMs);
    }

    @Bean
    public LoginUseCase loginUseCase(UserStore userStore, PasswordVerifier passwordVerifier,
                                     TokenIssuer tokenIssuer) {
        return new LoginUseCase(userStore, passwordVerifier, tokenIssuer);
    }

    @Bean
    public TenantStore tenantStore(JdbcTemplate jdbc) {
        return new JdbcTenantStore(jdbc);
    }

    @Bean
    public RegisterUseCase registerUseCase(UserStore userStore, TenantStore tenantStore,
                                           PasswordVerifier passwordVerifier, TokenIssuer tokenIssuer) {
        return new RegisterUseCase(userStore, tenantStore, passwordVerifier, tokenIssuer);
    }

    @Bean
    public PrincipalProvider principalProvider() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !(authentication.getPrincipal() instanceof AuthPrincipal principal)) {
                return Optional.empty();
            }
            return Optional.of(principal);
        };
    }

    @Bean
    public TenantResolver tenantResolver(PrincipalProvider principalProvider,
                                         @Value("${identity.auth-enabled:true}") boolean authEnabled) {
        return new TenantResolver(principalProvider, authEnabled);
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(TokenIssuer tokenIssuer,
                                                          @Value("${identity.auth-enabled:true}") boolean authEnabled) {
        return new JwtAuthenticationFilter(tokenIssuer, authEnabled);
    }
}
