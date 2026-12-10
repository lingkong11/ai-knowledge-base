package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.application.LoginUseCase;
import com.ai.kb.identity.domain.PasswordVerifier;
import com.ai.kb.identity.domain.TokenIssuer;
import com.ai.kb.identity.domain.UserStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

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
}
