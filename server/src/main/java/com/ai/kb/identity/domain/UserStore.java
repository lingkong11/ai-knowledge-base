package com.ai.kb.identity.domain;

import java.util.Optional;

public interface UserStore {
    Optional<UserAccount> findByUsername(String username);
}
