package com.ai.kb.service;

import com.ai.kb.dto.AuthResponse;
import com.ai.kb.dto.LoginRequest;
import com.ai.kb.dto.RegisterRequest;
import com.ai.kb.entity.User;
import com.ai.kb.repository.UserRepository;
import com.ai.kb.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AuthService 集成测试
 * 
 * 使用 H2 内存数据库进行完整集成测试。
 * 覆盖：注册、登录、Token刷新、异常场景
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AuthServiceTest {

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtUtils jwtUtils;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    // ═══════════════════════════════════════════════════════════════
    // 注册测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void register_shouldCreateUserAndReturnTokens() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("alice");
        req.setPassword("password123");
        req.setEmail("alice@example.com");

        AuthResponse resp = authService.register(req);

        assertNotNull(resp.getAccessToken());
        assertNotNull(resp.getRefreshToken());
        assertNotNull(resp.getUser());
        assertEquals("alice", resp.getUser().getUsername());
        assertEquals("alice@example.com", resp.getUser().getEmail());
        assertEquals("USER", resp.getUser().getRole());
    }

    @Test
    void register_shouldEncryptPassword() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("bob");
        req.setPassword("secret");
        req.setEmail("bob@example.com");

        authService.register(req);

        User saved = userRepository.findByUsername("bob").orElseThrow();
        assertNotEquals("secret", saved.getPassword()); // BCrypt加密后不同
        assertTrue(passwordEncoder.matches("secret", saved.getPassword()));
    }

    @Test
    void register_withDuplicateUsername_shouldThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("alice");
        req.setPassword("password123");
        req.setEmail("alice2@example.com");

        authService.register(req); // 第一次OK

        req.setEmail("alice3@example.com");
        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.register(req));
        assertTrue(ex.getMessage().contains("用户名已存在"));
    }

    @Test
    void register_withDuplicateEmail_shouldThrow() {
        RegisterRequest req1 = new RegisterRequest();
        req1.setUsername("user1"); req1.setPassword("pass"); req1.setEmail("same@e.com");
        authService.register(req1);

        RegisterRequest req2 = new RegisterRequest();
        req2.setUsername("user2"); req2.setPassword("pass"); req2.setEmail("same@e.com");
        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.register(req2));
        assertTrue(ex.getMessage().contains("邮箱"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 登录测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void login_shouldReturnTokens() {
        // 先注册
        RegisterRequest reg = new RegisterRequest();
        reg.setUsername("carol"); reg.setPassword("pwd123"); reg.setEmail("carol@e.com");
        authService.register(reg);

        // 再登录
        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("carol");
        loginReq.setPassword("pwd123");

        AuthResponse resp = authService.login(loginReq);

        assertNotNull(resp.getAccessToken());
        assertNotNull(resp.getRefreshToken());
        assertEquals("carol", resp.getUser().getUsername());
    }

    @Test
    void login_withWrongPassword_shouldThrow() {
        RegisterRequest reg = new RegisterRequest();
        reg.setUsername("dave"); reg.setPassword("correct"); reg.setEmail("dave@e.com");
        authService.register(reg);

        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("dave");
        loginReq.setPassword("wrong");

        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.login(loginReq));
        assertTrue(ex.getMessage().contains("密码错误") || ex.getMessage().contains("错误"));
    }

    @Test
    void login_withNonexistentUser_shouldThrow() {
        LoginRequest req = new LoginRequest();
        req.setUsername("ghost"); req.setPassword("any");

        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.login(req));
        assertTrue(ex.getMessage().contains("不存在") || ex.getMessage().contains("错误"));
    }

    @Test
    void login_withDisabledUser_shouldThrow() {
        // 注册并禁用
        RegisterRequest req = new RegisterRequest();
        req.setUsername("evelyn"); req.setPassword("pass"); req.setEmail("evelyn@e.com");
        AuthResponse resp = authService.register(req);
        UUID userId = jwtUtils.getUserIdFromToken(resp.getAccessToken());

        userRepository.findById(userId).ifPresent(u -> {
            u.setStatus(User.Status.DISABLED);
            userRepository.save(u);
        });

        LoginRequest loginReq = new LoginRequest();
        loginReq.setUsername("evelyn"); loginReq.setPassword("pass");

        RuntimeException ex = assertThrows(RuntimeException.class, () -> authService.login(loginReq));
        assertTrue(ex.getMessage().contains("禁用"));
    }

    // ═══════════════════════════════════════════════════════════════
    // Token 刷新测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void refreshToken_withValidRefreshToken_shouldReturnNewTokens() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("frank"); req.setPassword("pwd"); req.setEmail("frank@e.com");
        AuthResponse original = authService.register(req);
        String oldAccessToken = original.getAccessToken();
        String refreshToken = original.getRefreshToken();

        // 等一小段时间确保新token不同
        try { Thread.sleep(50); } catch (InterruptedException ignored) {}

        AuthResponse refreshed = authService.refreshToken(refreshToken);

        assertNotNull(refreshed.getAccessToken());
        assertNotNull(refreshed.getRefreshToken());
        assertNotEquals(oldAccessToken, refreshed.getAccessToken()); // 新token
    }

    @Test
    void refreshToken_withAccessToken_shouldThrow() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("grace"); req.setPassword("pwd"); req.setEmail("grace@e.com");
        AuthResponse resp = authService.register(req);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> authService.refreshToken(resp.getAccessToken()));
        assertTrue(ex.getMessage().contains("Refresh Token"));
    }

    @Test
    void refreshToken_withInvalidToken_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> authService.refreshToken("fake.refresh.token"));
        assertTrue(ex.getMessage().contains("无效"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 当前用户查询
    // ═══════════════════════════════════════════════════════════════

    @Test
    void getCurrentUser_shouldReturnUserDTO() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("henry"); req.setPassword("pwd"); req.setEmail("henry@e.com");
        AuthResponse resp = authService.register(req);
        UUID userId = jwtUtils.getUserIdFromToken(resp.getAccessToken());

        var userDTO = authService.getCurrentUser(userId);

        assertEquals("henry", userDTO.getUsername());
        assertEquals("henry@e.com", userDTO.getEmail());
        assertEquals("USER", userDTO.getRole());
    }
}
