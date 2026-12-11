package com.ai.kb.identity.interfaces;

import com.ai.kb.identity.application.DuplicateUsernameException;
import com.ai.kb.identity.application.LoginUseCase;
import com.ai.kb.identity.application.RegisterCommand;
import com.ai.kb.identity.application.RegisterUseCase;
import com.ai.kb.identity.application.RegistrationValidationException;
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
    private final RegisterUseCase registerUseCase;
    private final long expiresIn;

    public AuthController(LoginUseCase loginUseCase, RegisterUseCase registerUseCase,
                          @Value("${jwt.expiration-ms:7200000}") long expiresIn) {
        this.loginUseCase = loginUseCase;
        this.registerUseCase = registerUseCase;
        this.expiresIn = expiresIn;
    }

    @PostMapping("/login")
    public AuthDtos.LoginResponse login(@RequestBody AuthDtos.LoginRequest request) {
        LoginUseCase.LoginResult result = loginUseCase.login(request.username(), request.password());
        AuthPrincipal principal = result.principal();
        return AuthDtos.LoginResponse.of(result.token(), expiresIn, principal);
    }

    @PostMapping("/register")
    public AuthDtos.LoginResponse register(@RequestBody AuthDtos.RegisterRequest request) {
        RegisterUseCase.RegisterResult result = registerUseCase.register(
                new RegisterCommand(request.username(), request.password()));
        return AuthDtos.LoginResponse.of(result.token(), expiresIn, result.principal());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<AuthDtos.ErrorDto> handleBadCredentials(IllegalArgumentException exception) {
        return ResponseEntity.status(401).body(new AuthDtos.ErrorDto(exception.getMessage()));
    }

    @ExceptionHandler(RegistrationValidationException.class)
    public ResponseEntity<AuthDtos.ErrorDto> handleValidation(RegistrationValidationException exception) {
        return ResponseEntity.badRequest().body(new AuthDtos.ErrorDto(exception.getMessage()));
    }

    @ExceptionHandler(DuplicateUsernameException.class)
    public ResponseEntity<AuthDtos.ErrorDto> handleDuplicate(DuplicateUsernameException exception) {
        return ResponseEntity.status(409).body(new AuthDtos.ErrorDto(exception.getMessage()));
    }
}
