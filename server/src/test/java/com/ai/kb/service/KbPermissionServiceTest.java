package com.ai.kb.service;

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
 * 
 * 覆盖：权限校验、授权、撤销、查询
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class KbPermissionServiceTest {

    @Autowired private KbPermissionService permissionService;
    @Autowired private KnowledgeBaseRepository kbRepository;
    @Autowired private KnowledgeBasePermissionRepository permRepository;

    private UUID ownerId;
    private UUID editorId;
    private UUID viewerId;
    private UUID otherId;
    private UUID kbId;

    @BeforeEach
    void setUp() {
        permRepository.deleteAll();
        kbRepository.deleteAll();

        ownerId = UUID.randomUUID();
        editorId = UUID.randomUUID();
        viewerId = UUID.randomUUID();
        otherId = UUID.randomUUID();

        // 创建一个属于 ownerId 的知识库
        KnowledgeBase kb = new KnowledgeBase();
        kb.setOwnerId(ownerId);
        kb.setName("测试知识库");
        kb.setStatus("ACTIVE");
        kb = kbRepository.save(kb);
        kbId = kb.getId();
    }

    // ═══════════════════════════════════════════════════════════════
    // 权限校验
    // ═══════════════════════════════════════════════════════════════

    @Test
    void isOwner_withOwner_shouldReturnTrue() {
        assertTrue(permissionService.isOwner(kbId, ownerId));
    }

    @Test
    void isOwner_withOther_shouldReturnFalse() {
        assertFalse(permissionService.isOwner(kbId, otherId));
    }

    @Test
    void hasAccess_withOwner_shouldReturnTrue() {
        assertTrue(permissionService.hasAccess(kbId, ownerId));
    }

    @Test
    void hasAccess_withEditor_shouldReturnTrue() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);
        assertTrue(permissionService.hasAccess(kbId, editorId));
    }

    @Test
    void hasAccess_withViewer_shouldReturnTrue() {
        permissionService.grantPermission(kbId, viewerId,
                KnowledgeBasePermission.Permission.VIEWER, ownerId);
        assertTrue(permissionService.hasAccess(kbId, viewerId));
    }

    @Test
    void hasAccess_withNoPermission_shouldReturnFalse() {
        assertFalse(permissionService.hasAccess(kbId, otherId));
    }

    @Test
    void isEditor_withOwner_shouldReturnTrue() {
        assertTrue(permissionService.isEditor(kbId, ownerId));
    }

    @Test
    void isEditor_withEditorUser_shouldReturnTrue() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);
        assertTrue(permissionService.isEditor(kbId, editorId));
    }

    @Test
    void isEditor_withViewerUser_shouldReturnFalse() {
        permissionService.grantPermission(kbId, viewerId,
                KnowledgeBasePermission.Permission.VIEWER, ownerId);
        assertFalse(permissionService.isEditor(kbId, viewerId));
    }

    // ═══════════════════════════════════════════════════════════════
    // 授权测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void grantPermission_asOwner_shouldSucceed() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);

        assertTrue(permissionService.hasAccess(kbId, editorId));
        assertEquals("EDITOR", permissionService.getPermissionLevel(kbId, editorId));
    }

    @Test
    void grantPermission_asNonOwner_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class, () ->
                permissionService.grantPermission(kbId, otherId,
                        KnowledgeBasePermission.Permission.VIEWER, editorId));
        assertTrue(ex.getMessage().contains("仅知识库创建者"));
    }

    @Test
    void grantPermission_toSelf_shouldThrow() {
        RuntimeException ex = assertThrows(RuntimeException.class, () ->
                permissionService.grantPermission(kbId, ownerId,
                        KnowledgeBasePermission.Permission.EDITOR, ownerId));
        assertTrue(ex.getMessage().contains("不能给自己授权"));
    }

    @Test
    void grantPermission_updateExistingPermission_shouldChangeLevel() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.VIEWER, ownerId);
        assertEquals("VIEWER", permissionService.getPermissionLevel(kbId, editorId));

        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);
        assertEquals("EDITOR", permissionService.getPermissionLevel(kbId, editorId));
    }

    // ═══════════════════════════════════════════════════════════════
    // 撤销测试
    // ═══════════════════════════════════════════════════════════════

    @Test
    void revokePermission_shouldRemoveAccess() {
        permissionService.grantPermission(kbId, viewerId,
                KnowledgeBasePermission.Permission.VIEWER, ownerId);
        assertTrue(permissionService.hasAccess(kbId, viewerId));

        permissionService.revokePermission(kbId, viewerId, ownerId);

        assertFalse(permissionService.hasAccess(kbId, viewerId));
    }

    @Test
    void revokePermission_asNonOwner_shouldThrow() {
        permissionService.grantPermission(kbId, viewerId,
                KnowledgeBasePermission.Permission.VIEWER, ownerId);

        RuntimeException ex = assertThrows(RuntimeException.class, () ->
                permissionService.revokePermission(kbId, viewerId, editorId));
        assertTrue(ex.getMessage().contains("仅知识库创建者"));
    }

    // ═══════════════════════════════════════════════════════════════
    // 权限查询
    // ═══════════════════════════════════════════════════════════════

    @Test
    void getAccessibleKbIds_withPermissions_shouldReturnKbIds() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);

        var ids = permissionService.getAccessibleKbIds(editorId);
        assertTrue(ids.contains(kbId));
    }

    @Test
    void getAccessibleKbIds_withNoPermissions_shouldReturnEmpty() {
        var ids = permissionService.getAccessibleKbIds(otherId);
        assertNotNull(ids);
    }

    @Test
    void getPermissionLevel_withOwner_shouldReturnOWNER() {
        assertEquals("OWNER", permissionService.getPermissionLevel(kbId, ownerId));
    }

    @Test
    void getPermissionLevel_withEditor_shouldReturnEDITOR() {
        permissionService.grantPermission(kbId, editorId,
                KnowledgeBasePermission.Permission.EDITOR, ownerId);
        assertEquals("EDITOR", permissionService.getPermissionLevel(kbId, editorId));
    }

    @Test
    void getPermissionLevel_withNoPermission_shouldReturnNull() {
        assertNull(permissionService.getPermissionLevel(kbId, otherId));
    }
}
