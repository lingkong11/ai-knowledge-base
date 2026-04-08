package com.ai.kb.service;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.KnowledgeBasePermission;
import com.ai.kb.repository.KnowledgeBasePermissionRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 知识库权限服务
 * 
 * 核心职责：
 * - 权限校验（用户能否访问/操作指定知识库）
 * - 权限授予（属主可授予其他用户 EDITOR/VIEWER 权限）
 * - 权限查询（查询知识库的所有权限）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KbPermissionService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KnowledgeBasePermissionRepository permissionRepository;

    // ═══════════════════════════════════════════════════════════════
    // 权限校验（最核心的方法，供其他Service调用）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 判断用户是否为知识库属主
     */
    public boolean isOwner(UUID knowledgeBaseId, UUID userId) {
        return knowledgeBaseRepository.existsByIdAndOwnerId(knowledgeBaseId, userId);
    }

    /**
     * 判断用户对知识库是否有任意权限（属主 或 被授权）
     *
     * @param knowledgeBaseId 知识库ID
     * @param userId          用户ID
     * @return true=可访问
     */
    public boolean hasAccess(UUID knowledgeBaseId, UUID userId) {
        // 属主
        if (isOwner(knowledgeBaseId, userId)) return true;
        // 被授权
        return permissionRepository.existsByKnowledgeBaseIdAndUserId(knowledgeBaseId, userId);
    }

    /**
     * 判断用户是否为知识库的编辑者（属主 或 EDITOR）
     *
     * @param knowledgeBaseId 知识库ID
     * @param userId          用户ID
     * @return true=可编辑
     */
    public boolean isEditor(UUID knowledgeBaseId, UUID userId) {
        if (isOwner(knowledgeBaseId, userId)) return true;
        return permissionRepository
                .findByKnowledgeBaseIdAndUserId(knowledgeBaseId, userId)
                .map(p -> p.getPermission() == KnowledgeBasePermission.Permission.EDITOR)
                .orElse(false);
    }

    /**
     * 获取用户可访问的所有知识库ID
     * 用于 KnowledgeBaseRepository 查询时的过滤条件
     *
     * @param userId 用户ID
     * @return 可访问的知识库ID列表（含属主的）
     */
    public List<UUID> getAccessibleKbIds(UUID userId) {
        List<UUID> authorizedIds = permissionRepository.findKnowledgeBaseIdsByUserId(userId);
        return authorizedIds;
    }

    // ═══════════════════════════════════════════════════════════════
    // 权限管理（属主操作）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 授予用户知识库权限（仅属主可操作）
     *
     * @param knowledgeBaseId 知识库ID
     * @param targetUserId   被授权用户ID
     * @param permission     权限类型（EDITOR/VIEWER）
     * @param grantedBy      授权人ID（当前属主）
     */
    @Transactional
    public void grantPermission(UUID knowledgeBaseId, UUID targetUserId,
                                 KnowledgeBasePermission.Permission permission,
                                 UUID grantedBy) {
        // 1. 验证知识库存在
        KnowledgeBase kb = knowledgeBaseRepository.findById(knowledgeBaseId)
                .orElseThrow(() -> new RuntimeException("知识库不存在"));

        // 2. 验证是属主操作
        if (!kb.getOwnerId().equals(grantedBy)) {
            throw new RuntimeException("仅知识库创建者可授予权限");
        }

        // 3. 不能给自己授权
        if (targetUserId.equals(grantedBy)) {
            throw new RuntimeException("不能给自己授权");
        }

        // 4. 创建或更新权限记录
        KnowledgeBasePermission existing =
                permissionRepository.findByKnowledgeBaseIdAndUserId(knowledgeBaseId, targetUserId)
                        .orElse(null);

        if (existing != null) {
            // 更新权限类型
            existing.setPermission(permission);
            existing.setGrantedBy(grantedBy);
            permissionRepository.save(existing);
            log.info("[Permission] 更新权限，KB:{} -> 用户:{}，权限:{}",
                    knowledgeBaseId, targetUserId, permission);
        } else {
            // 新建权限记录
            KnowledgeBasePermission newPerm = new KnowledgeBasePermission();
            newPerm.setKnowledgeBaseId(knowledgeBaseId);
            newPerm.setUserId(targetUserId);
            newPerm.setPermission(permission);
            newPerm.setGrantedBy(grantedBy);
            permissionRepository.save(newPerm);
            log.info("[Permission] 授予权限，KB:{} -> 用户:{}，权限:{}",
                    knowledgeBaseId, targetUserId, permission);
        }
    }

    /**
     * 撤销用户权限
     */
    @Transactional
    public void revokePermission(UUID knowledgeBaseId, UUID targetUserId, UUID grantedBy) {
        KnowledgeBase kb = knowledgeBaseRepository.findById(knowledgeBaseId)
                .orElseThrow(() -> new RuntimeException("知识库不存在"));

        if (!kb.getOwnerId().equals(grantedBy)) {
            throw new RuntimeException("仅知识库创建者可撤销权限");
        }

        // 查找并删除对应权限记录
        permissionRepository.findByKnowledgeBaseIdAndUserId(knowledgeBaseId, targetUserId)
                .ifPresent(permissionRepository::delete);
        log.info("[Permission] 撤销权限，KB:{} -> 用户:{}", knowledgeBaseId, targetUserId);
    }

    /**
     * 查询知识库的所有权限记录（属主查看）
     */
    public List<KnowledgeBasePermission> getPermissions(UUID knowledgeBaseId, UUID requesterId) {
        KnowledgeBase kb = knowledgeBaseRepository.findById(knowledgeBaseId)
                .orElseThrow(() -> new RuntimeException("知识库不存在"));

        if (!kb.getOwnerId().equals(requesterId)) {
            throw new RuntimeException("仅知识库创建者可查看权限");
        }

        return permissionRepository.findByKnowledgeBaseId(knowledgeBaseId);
    }

    /**
     * 获取用户对某知识库的具体权限描述（属主/EDITOR/VIEWER）
     */
    public String getPermissionLevel(UUID knowledgeBaseId, UUID userId) {
        if (isOwner(knowledgeBaseId, userId)) return "OWNER";
        return permissionRepository
                .findByKnowledgeBaseIdAndUserId(knowledgeBaseId, userId)
                .map(p -> p.getPermission().name())
                .orElse(null);
    }
}
