package com.ai.kb.service;

import com.ai.kb.dto.CreateKnowledgeBaseRequest;
import com.ai.kb.dto.RegisterRequest;
import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.KnowledgeBasePermission;
import com.ai.kb.repository.KnowledgeBasePermissionRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * KbPermissionService 集成测试
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class KbPermissionServiceTest {

    @Autowired private KbPermissionService permissionService;
    @Autowired private KnowledgeBasePermissionRepository permissionRepository;
    @Autowired private KnowledgeBaseRepository kbRepository;
    @Autowired private KnowledgeBaseService kbService;
    @Autowired private AuthService authService;

    private UUID ownerId;
    private UUID editorId;
    private UUID viewerId;
    private UUID kbId;

    @BeforeEach
    void setUp() {
        // 创建测试用户
        ownerId = createUser("owner");
        editorId = createUser("editor");
        viewerId = createUser("viewer");

        // 创建知识库
        CreateKnowledgeBaseRequest req = new CreateKnowledgeBaseRequest();
        req.setName("权限测试库");
        var kb = kbService.create(req, ownerId);
        kbId = kb.getId();
    }

    private UUID createUser(String prefix) {
        RegisterRequest req = new RegisterRequest();
        req.setUsername(prefix + System.currentTimeMillis());
        req.setPassword("password123");
        req.setEmail(prefix + "@" + System.currentTimeMillis() + ".com");
        var resp = authService.register(req);
        return UUID.fromString(resp.getUser().getId());
    }

    @Test
    void grantPermission_shouldCreatePermission() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);

        var perms = permissionRepository.findByKnowledgeBaseId(kbId);
        assertEquals(2, perms.size()); // OWNER + EDITOR

        var editorPerm = perms.stream()
                .filter(p -> p.getUserId().equals(editorId))
                .findFirst();
        assertTrue(editorPerm.isPresent());
        assertEquals(KnowledgeBasePermission.Permission.EDITOR, editorPerm.get().getPermission());
    }

    @Test
    void grantPermission_withNonOwner_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> permissionService.grantPermission(kbId, viewerId, KnowledgeBasePermission.Permission.VIEWER, editorId));
        assertTrue(ex.getMessage().contains("权限") || ex.getMessage().contains("无权"));
    }

    @Test
    void grantPermission_duplicate_shouldUpdate() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.VIEWER, ownerId);

        var perm = permissionRepository.findByKnowledgeBaseIdAndUserId(kbId, editorId).orElseThrow();
        assertEquals(KnowledgeBasePermission.Permission.VIEWER, perm.getPermission());
    }

    @Test
    void revokePermission_shouldRemovePermission() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);
        permissionService.revokePermission(kbId, editorId, ownerId);

        assertFalse(permissionRepository.findByKnowledgeBaseIdAndUserId(kbId, editorId).isPresent());
    }

    @Test
    void revokePermission_withNonOwner_shouldThrow() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> permissionService.revokePermission(kbId, editorId, editorId));
        assertTrue(ex.getMessage().contains("权限"));
    }

    @Test
    void revokePermission_cannotRevokeOwner() {
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> permissionService.revokePermission(kbId, ownerId, ownerId));
        assertTrue(ex.getMessage().contains("所有者"));
    }

    @Test
    void getPermission_shouldReturnPermission() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);

        var perm = permissionService.getPermission(kbId, editorId);
        assertEquals(KnowledgeBasePermission.Permission.EDITOR, perm);
    }

    @Test
    void getPermission_noPermission_shouldReturnNull() {
        var perm = permissionService.getPermission(kbId, UUID.randomUUID());
        assertNull(perm);
    }

    @Test
    void hasPermission_shouldCheckAccess() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);

        assertTrue(permissionService.hasPermission(kbId, ownerId, KnowledgeBasePermission.Permission.VIEWER));
        assertTrue(permissionService.hasPermission(kbId, editorId, KnowledgeBasePermission.Permission.VIEWER));
        assertTrue(permissionService.hasPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR));
        assertFalse(permissionService.hasPermission(kbId, editorId, KnowledgeBasePermission.Permission.OWNER));
    }

    @Test
    void listPermissions_shouldReturnAllPermissions() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);
        permissionService.grantPermission(kbId, viewerId, KnowledgeBasePermission.Permission.VIEWER, ownerId);

        var perms = permissionService.listPermissions(kbId);
        assertEquals(3, perms.size());
    }

    @Test
    void canEdit_shouldReturnCorrectResult() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);
        permissionService.grantPermission(kbId, viewerId, KnowledgeBasePermission.Permission.VIEWER, ownerId);

        assertTrue(permissionService.canEdit(kbId, ownerId));
        assertTrue(permissionService.canEdit(kbId, editorId));
        assertFalse(permissionService.canEdit(kbId, viewerId));
        assertFalse(permissionService.canEdit(kbId, UUID.randomUUID()));
    }

    @Test
    void canView_shouldReturnCorrectResult() {
        permissionService.grantPermission(kbId, editorId, KnowledgeBasePermission.Permission.EDITOR, ownerId);
        permissionService.grantPermission(kbId, viewerId, KnowledgeBasePermission.Permission.VIEWER, ownerId);

        assertTrue(permissionService.canView(kbId, ownerId));
        assertTrue(permissionService.canView(kbId, editorId));
        assertTrue(permissionService.canView(kbId, viewerId));
        assertFalse(permissionService.canView(kbId, UUID.randomUUID()));
    }
}
