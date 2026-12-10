package com.ai.kb.identity.domain;

import java.util.Optional;

public interface PrincipalProvider {
    Optional<AuthPrincipal> current();
}
