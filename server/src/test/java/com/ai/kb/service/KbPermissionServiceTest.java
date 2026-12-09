package com.ai.kb.service;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.KnowledgeBasePermission;
import com.ai.kb.repository.KnowledgeBasePermissionRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 知识库权限服务：属主判定、授权/撤销、权限等级全分支覆盖。 */
class KbPermissionServiceTest {

    private KnowledgeBaseRepository kbRepo;
    private KnowledgeBasePermissionRepository permRepo;
    private KbPermissionService service;

    private final UUID kbId = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        kbRepo = Mockito.mock(KnowledgeBaseRepository.class);
        permRepo = Mockito.mock(KnowledgeBasePermissionRepository.class);
        service = new KbPermissionService(kbRepo, permRepo);
    }

    private KnowledgeBase kb() {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(kbId);
        kb.setOwnerId(owner);
        return kb;
    }

    private KnowledgeBasePermission perm(KnowledgeBasePermission.Permission p) {
        KnowledgeBasePermission perm = new KnowledgeBasePermission();
        perm.setKnowledgeBaseId(kbId);
        perm.setUserId(other);
        perm.setPermission(p);
        perm.setGrantedBy(owner);
        return perm;
    }

    // ── isOwner / hasAccess ──

    @Test
    void isOwnerDelegatesToRepository() {
        when(kbRepo.existsByIdAndOwnerId(kbId, owner)).thenReturn(true);
        assertTrue(service.isOwner(kbId, owner));
        assertFalse(service.isOwner(kbId, other));
    }

    @Test
    void hasAccessTrueForOwnerWithoutPermissionLookup() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(true);
        assertTrue(service.hasAccess(kbId, other));
        verify(permRepo, never()).existsByKnowledgeBaseIdAndUserId(any(), any());
    }

    @Test
    void hasAccessTrueForAuthorizedUser() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.existsByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(true);
        assertTrue(service.hasAccess(kbId, other));
    }

    @Test
    void hasAccessFalseForStranger() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.existsByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(false);
        assertFalse(service.hasAccess(kbId, other));
    }

    // ── isEditor / getPermissionLevel ──

    @Test
    void isEditorTrueForOwner() {
        when(kbRepo.existsByIdAndOwnerId(kbId, owner)).thenReturn(true);
        assertTrue(service.isEditor(kbId, owner));
        verify(permRepo, never()).findByKnowledgeBaseIdAndUserId(any(), any());
    }

    @Test
    void isEditorTrueForEditorPermission() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other))
                .thenReturn(Optional.of(perm(KnowledgeBasePermission.Permission.EDITOR)));
        assertTrue(service.isEditor(kbId, other));
    }

    @Test
    void isEditorFalseForViewerPermission() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other))
                .thenReturn(Optional.of(perm(KnowledgeBasePermission.Permission.VIEWER)));
        assertFalse(service.isEditor(kbId, other));
    }

    @Test
    void isEditorFalseWhenNoPermission() {
        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.empty());
        assertFalse(service.isEditor(kbId, other));
    }

    @Test
    void permissionLevelReportsOwnerEditorViewerAndNull() {
        when(kbRepo.existsByIdAndOwnerId(kbId, owner)).thenReturn(true);
        assertEquals("OWNER", service.getPermissionLevel(kbId, owner));

        when(kbRepo.existsByIdAndOwnerId(kbId, other)).thenReturn(false);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other))
                .thenReturn(Optional.of(perm(KnowledgeBasePermission.Permission.EDITOR)));
        assertEquals("EDITOR", service.getPermissionLevel(kbId, other));

        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other))
                .thenReturn(Optional.of(perm(KnowledgeBasePermission.Permission.VIEWER)));
        assertEquals("VIEWER", service.getPermissionLevel(kbId, other));

        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.empty());
        assertNull(service.getPermissionLevel(kbId, other));
    }

    @Test
    void accessibleKbIdsDelegatesToRepository() {
        List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID());
        when(permRepo.findKnowledgeBaseIdsByUserId(other)).thenReturn(ids);
        assertEquals(ids, service.getAccessibleKbIds(other));
    }

    // ── grantPermission ──

    @Test
    void grantPermissionCreatesNewRecord() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.empty());

        service.grantPermission(kbId, other, KnowledgeBasePermission.Permission.EDITOR, owner);

        ArgumentCaptor<KnowledgeBasePermission> captor = ArgumentCaptor.forClass(KnowledgeBasePermission.class);
        verify(permRepo).save(captor.capture());
        assertEquals(other, captor.getValue().getUserId());
        assertEquals(KnowledgeBasePermission.Permission.EDITOR, captor.getValue().getPermission());
        assertEquals(owner, captor.getValue().getGrantedBy());
    }

    @Test
    void grantPermissionUpdatesExistingRecord() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        KnowledgeBasePermission existing = perm(KnowledgeBasePermission.Permission.VIEWER);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.of(existing));

        service.grantPermission(kbId, other, KnowledgeBasePermission.Permission.EDITOR, owner);

        assertEquals(KnowledgeBasePermission.Permission.EDITOR, existing.getPermission());
        verify(permRepo).save(existing);
    }

    @Test
    void grantPermissionRejectsMissingKb() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class,
                () -> service.grantPermission(kbId, other, KnowledgeBasePermission.Permission.VIEWER, owner));
        verify(permRepo, never()).save(any());
    }

    @Test
    void grantPermissionRejectsNonOwner() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        assertThrows(RuntimeException.class,
                () -> service.grantPermission(kbId, other, KnowledgeBasePermission.Permission.VIEWER, UUID.randomUUID()));
    }

    @Test
    void grantPermissionRejectsSelfGrant() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        assertThrows(RuntimeException.class,
                () -> service.grantPermission(kbId, owner, KnowledgeBasePermission.Permission.VIEWER, owner));
    }

    // ── revokePermission / getPermissions ──

    @Test
    void revokePermissionDeletesExistingRecord() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        KnowledgeBasePermission existing = perm(KnowledgeBasePermission.Permission.VIEWER);
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.of(existing));

        service.revokePermission(kbId, other, owner);
        verify(permRepo).delete(existing);
    }

    @Test
    void revokePermissionNoopWhenNoRecord() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        when(permRepo.findByKnowledgeBaseIdAndUserId(kbId, other)).thenReturn(Optional.empty());
        service.revokePermission(kbId, other, owner);
        verify(permRepo, never()).delete(any());
    }

    @Test
    void revokePermissionRejectsNonOwner() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        assertThrows(RuntimeException.class, () -> service.revokePermission(kbId, other, UUID.randomUUID()));
    }

    @Test
    void getPermissionsReturnsListForOwner() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        List<KnowledgeBasePermission> list = List.of(perm(KnowledgeBasePermission.Permission.VIEWER));
        when(permRepo.findByKnowledgeBaseId(kbId)).thenReturn(list);
        assertEquals(list, service.getPermissions(kbId, owner));
    }

    @Test
    void getPermissionsRejectsNonOwnerAndMissingKb() {
        when(kbRepo.findById(kbId)).thenReturn(Optional.of(kb()));
        assertThrows(RuntimeException.class, () -> service.getPermissions(kbId, other));

        when(kbRepo.findById(kbId)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.getPermissions(kbId, owner));
    }
}
