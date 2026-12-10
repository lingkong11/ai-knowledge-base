package com.ai.kb.identity.domain;

import java.util.Optional;

public interface TokenIssuer {
    String issue(AuthPrincipal principal);

    Optional<AuthPrincipal> parse(String token);
}
