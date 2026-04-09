package com.ai.kb.service;

import com.ai.kb.dto.CreateKnowledgeBaseRequest;
import com.ai.kb.dto.RegisterRequest;
import com.ai.kb.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AdminService 集成测试
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AdminServiceTest {

    @Autowired private AdminService adminService;
    @Autowired private AuthService authService;
    @Autowired private KnowledgeBaseService kbService;

    private UUID adminId;
    private UUID userId;

    @BeforeEach
    void setUp() {
        // 创建管理员用户
        RegisterRequest adminReq = new RegisterRequest();
        adminReq.setUsername("admin" + System.currentTimeMillis());
        adminReq.setPassword("password123");
        adminReq.setEmail("admin@" + System.currentTimeMillis() + ".com");
        var adminResp = authService.register(adminReq);
        adminId = UUID.fromString(adminResp.getUser().getId());
        // 设置为管理员角色
        var adminUser = authService.getCurrentUserEntity(adminId);
        adminUser.setRole(User.Role.ADMIN);

        // 创建普通用户
        RegisterRequest userReq = new RegisterRequest();
        userReq.setUsername("user" + System.currentTimeMillis());
        userReq.setPassword("password123");
        userReq.setEmail("user@" + System.currentTimeMillis() + ".com");
        var userResp = authService.register(userReq);
        userId = UUID.fromString(userResp.getUser().getId());
    }

    @Test
    void getStats_shouldReturnSystemStats() {
        // 创建一些数据
        CreateKnowledgeBaseRequest kbReq = new CreateKnowledgeBaseRequest();
        kbReq.setName("统计测试库");
        kbService.create(kbReq, userId);

        var stats = adminService.getStats();

        assertNotNull(stats);
        assertTrue(stats.containsKey("totalUsers"));
        assertTrue(stats.containsKey("totalKnowledgeBases"));
        assertTrue(stats.containsKey("totalDocuments"));
        assertTrue((Long) stats.get("totalUsers") >= 2);
        assertTrue((Long) stats.get("totalKnowledgeBases") >= 1);
    }

    @Test
    void listUsers_shouldReturnPagedUsers() {
        var result = adminService.listUsers(org.springframework.data.domain.PageRequest.of(0, 10), null);

        assertNotNull(result);
        assertTrue(result.getTotalElements() >= 2);
    }

    @Test
    void listUsers_withKeyword_shouldFilter() {
        var result = adminService.listUsers(
                org.springframework.data.domain.PageRequest.of(0, 10), "admin");

        assertTrue(result.getTotalElements() >= 1);
    }

    @Test
    void setUserRole_shouldChangeRole() {
        adminService.setUserRole(userId, User.Role.ADMIN, adminId);

        var user = authService.getCurrentUser(userId);
        assertEquals("ADMIN", user.getRole());
    }

    @Test
    void setUserRole_withNonAdmin_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> adminService.setUserRole(adminId, User.Role.USER, userId));
        assertTrue(ex.getMessage().contains("权限") || ex.getMessage().contains("ADMIN"));
    }

    @Test
    void setUserStatus_shouldDisableUser() {
        adminService.setUserStatus(userId, true, adminId);

        var user = authService.getCurrentUserEntity(userId);
        assertEquals(User.Status.DISABLED, user.getStatus());
    }

    @Test
    void deleteUser_shouldRemoveUser() {
        // 创建临时用户
        RegisterRequest req = new RegisterRequest();
        req.setUsername("temp" + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail("temp@" + System.currentTimeMillis() + ".com");
        var resp = authService.register(req);
        UUID tempId = UUID.fromString(resp.getUser().getId());

        adminService.deleteUser(tempId, adminId);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> authService.getCurrentUser(tempId));
        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void listAllKnowledgeBases_shouldReturnAllKBs() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("Admin查看测试");
        kbService.create(req, userId);

        var result = adminService.listAllKnowledgeBases(
                org.springframework.data.domain.PageRequest.of(0, 10), null);

        assertTrue(result.getTotalElements() >= 1);
    }

    @Test
    void forceDeleteKnowledgeBase_shouldRemoveKB() {
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("强制删除测试");
        var kb = kbService.create(req, userId);

        adminService.forceDeleteKnowledgeBase(kb.getId(), adminId);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> kbService.getById(kb.getId()));
        assertTrue(ex.getMessage().contains("不存在"));
    }
}
