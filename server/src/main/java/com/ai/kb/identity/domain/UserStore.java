package com.ai.kb.identity.domain;

import java.util.Optional;

public interface UserStore {
    Optional<UserAccount> findByUsername(String username);

    // 默认复用 findByUsername，避免破坏既有只读 lambda 桩。
    default boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }

    // 默认抛出；写入由 JdbcUserStore 覆盖，注册链路必须可写。
    default void save(UserAccount account) {
        throw new UnsupportedOperationException("用户存储不支持写入");
    }
}
