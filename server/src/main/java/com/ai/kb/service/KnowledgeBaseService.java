package com.ai.kb.service;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 知识库服务
 * 
 * 核心职责：知识库的 CRUD 操作（创建/查询/更新/删除）。
 * 
 * 权限说明：
 * - 创建：任何登录用户均可创建（自动设置ownerId）
 * - 查询：仅属主或被授权用户可见
 * - 更新：仅属主或 EDITOR 权限用户可操作
 * - 删除：仅属主可操作
 * 
 * 注意：所有涉及用户权限的方法需传入 userId 参数，
 * 由 Controller 从 SecurityContext 获取当前用户后传入。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KbPermissionService permissionService;
    private final EmbeddingService embeddingService;

    /**
     * 创建知识库（自动设置ownerId）
     *
     * @param kb     知识库对象（不含ownerId）
     * @param userId 创建者ID
     * @return 创建后的知识库
     */
    @Transactional
    public KnowledgeBase create(KnowledgeBase kb, UUID userId) {
        kb.setOwnerId(userId);  // 自动绑定创建者
        KnowledgeBase saved = knowledgeBaseRepository.save(kb);
        log.info("[KB Service] 创建知识库，id:{}，name:{}，owner:{}",
                saved.getId(), saved.getName(), userId);
        return saved;
    }

    /**
     * 获取当前用户可访问的所有知识库（属主 + 被授权）
     *
     * @param userId 当前用户ID
     * @return 知识库列表
     */
    public List<KnowledgeBase> findAccessible(UUID userId) {
        List<UUID> authorizedKbIds = permissionService.getAccessibleKbIds(userId);
        List<KnowledgeBase> owned = knowledgeBaseRepository
                .findByOwnerIdOrderByCreatedAtDesc(userId);
        List<KnowledgeBase> authorized = knowledgeBaseRepository
                .findAccessibleKnowledgeBases(userId, authorizedKbIds);

        // 合并去重（属主的在owned中，被授权的在authorized中）
        // owned已包含，属主的不会在authorized中重复出现
        return authorized;
    }

    /**
     * 查询所有知识库（Admin专用，无权限过滤）
     */
    public List<KnowledgeBase> findAllForAdmin() {
        return knowledgeBaseRepository.findAllByOrderByCreatedAtDesc();
    }

    /**
     * 根据ID获取知识库（需校验访问权限）
     *
     * @param kbId   知识库ID
     * @param userId 当前用户ID
     * @return 知识库对象
     * @throws RuntimeException 无权限时抛出
     */
    public KnowledgeBase findById(UUID kbId, UUID userId) {
        KnowledgeBase kb = knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new RuntimeException("知识库不存在: " + kbId));

        if (!permissionService.hasAccess(kbId, userId)) {
            throw new RuntimeException("无权访问该知识库");
        }
        return kb;
    }

    /**
     * 根据ID获取知识库（无权限校验，仅用于内部）
     */
    public KnowledgeBase findByIdInternal(UUID kbId) {
        return knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new RuntimeException("知识库不存在: " + kbId));
    }

    /**
     * 更新知识库（需编辑权限：属主或EDITOR）
     *
     * @param kbId   知识库ID
     * @param update 更新内容
     * @param userId 当前用户ID
     * @return 更新后的知识库
     */
    @Transactional
    public KnowledgeBase update(UUID kbId, KnowledgeBase update, UUID userId) {
        // 权限校验
        if (!permissionService.isEditor(kbId, userId)) {
            throw new RuntimeException("无编辑权限，仅属主或编辑者可修改");
        }

        KnowledgeBase existing = knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new RuntimeException("知识库不存在: " + kbId));

        existing.setName(update.getName());
        existing.setDescription(update.getDescription());
        existing.setEmbeddingModel(update.getEmbeddingModel());
        existing.setChunkSize(update.getChunkSize());
        existing.setChunkOverlap(update.getChunkOverlap());
        existing.setCategoryId(update.getCategoryId());
        // status 仅属主可修改
        if (permissionService.isOwner(kbId, userId)) {
            existing.setStatus(update.getStatus());
        }

        log.info("[KB Service] 更新知识库，id:{}，by user:{}", kbId, userId);
        return knowledgeBaseRepository.save(existing);
    }

    /**
     * 删除知识库（仅属主可操作）
     *
     * @param kbId   知识库ID
     * @param userId 当前用户ID
     */
    @Transactional
    public void delete(UUID kbId, UUID userId) {
        if (!permissionService.isOwner(kbId, userId)) {
            throw new RuntimeException("仅知识库创建者可删除");
        }
        log.info("[KB Service] 删除知识库，id:{}，by user:{}", kbId, userId);
        embeddingService.clearKnowledgeBase(kbId);
        knowledgeBaseRepository.deleteById(kbId);
    }

    /**
     * 强制删除（Admin专用，不校验权限）
     *
     * @param kbId 知识库ID
     */
    @Transactional
    public void forceDelete(UUID kbId) {
        log.info("[KB Service] Admin强制删除知识库，id:{}", kbId);
        embeddingService.clearKnowledgeBase(kbId);
        knowledgeBaseRepository.deleteById(kbId);
    }

    /**
     * 更新文档统计（DocumentService调用，更新冗余字段）
     *
     * @param kbId      知识库ID
     * @param docCount  文档数量
     * @param chunkCount 切片数量
     */
    @Transactional
    public void updateDocumentStats(UUID kbId, int docCount, int chunkCount) {
        KnowledgeBase kb = findByIdInternal(kbId);
        kb.setDocumentCount(docCount);
        kb.setChunkCount(chunkCount);
        knowledgeBaseRepository.save(kb);
    }
}
