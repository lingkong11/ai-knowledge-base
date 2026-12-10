package com.ai.kb.identity.interfaces;

import com.ai.kb.identity.application.LoginUseCase;
import com.ai.kb.identity.domain.AuthPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginUseCase loginUseCase;
    private final long expiresIn;

    public AuthController(LoginUseCase loginUseCase,
                          @Value("${jwt.expiration-ms:7200000}") long expiresIn) {
        this.loginUseCase = loginUseCase;
        this.expiresIn = expiresIn;
    }

    @PostMapping("/login")
    public AuthDtos.LoginResponse login(@RequestBody AuthDtos.LoginRequest request) {
        LoginUseCase.LoginResult result = loginUseCase.login(request.username(), request.password());
        AuthPrincipal principal = result.principal();
        return AuthDtos.LoginResponse.of(result.token(), expiresIn, principal);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<AuthDtos.ErrorDto> handleBadCredentials(IllegalArgumentException exception) {
        return ResponseEntity.status(401).body(new AuthDtos.ErrorDto(exception.getMessage()));
    }
}
