package com.ai.kb.identity.interfaces;

import com.ai.kb.identity.domain.AuthPrincipal;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(String username, String password) {
    }

    public record RegisterRequest(String username, String password) {
    }

    public record LoginResponse(String token, String tokenType, long expiresIn,
                                String userId, String tenantId, String role) {
        public static LoginResponse of(String token, long expiresIn, AuthPrincipal principal) {
            return new LoginResponse(token, "Bearer", expiresIn, principal.userId(),
                    principal.tenantId(), principal.role().name());
        }
    }

    public record ErrorDto(String error) {
    }
}
