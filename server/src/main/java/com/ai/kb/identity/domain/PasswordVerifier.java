package com.ai.kb.identity.domain;

public interface PasswordVerifier {
    boolean matches(String rawPassword, String storedHash);

    // 默认抛出以兼容既有函数式 lambda；注册必须走 Bcrypt 实现覆盖此方法。
    default String encode(String rawPassword) {
        throw new UnsupportedOperationException("口令哈希未实现");
    }
}
