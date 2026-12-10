package com.ai.kb.identity.domain;

public record UserAccount(String userId, String tenantId, String username,
                          String passwordHash, TenantRole role, String status) {
}
