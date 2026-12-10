package com.ai.kb.identity.domain;

public interface PasswordVerifier {
    boolean matches(String rawPassword, String storedHash);
}
