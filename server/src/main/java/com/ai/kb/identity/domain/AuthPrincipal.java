package com.ai.kb.identity.domain;

/**
 * 已认证用户，claims 的领域镜像。不依赖 Spring Security 类型。
 */
public record AuthPrincipal(String userId, String tenantId, String username, TenantRole role) {
}
