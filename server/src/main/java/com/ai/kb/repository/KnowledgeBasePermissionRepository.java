package com.ai.kb.repository;

import com.ai.kb.entity.KnowledgeBasePermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 知识库权限数据访问层
 */
@Repository
public interface KnowledgeBasePermissionRepository extends JpaRepository<KnowledgeBasePermission, UUID> {

    /**
     * 查询用户对指定知识库的所有权限记录
     */
    Optional<KnowledgeBasePermission> findByKnowledgeBaseIdAndUserId(
            UUID knowledgeBaseId, UUID userId);

    /**
     * 查询用户拥有的所有知识库ID列表（包含属主和被授权的知识库）
     *
     * @param userId 用户ID
     * @return 知识库ID列表
     */
    @Query("SELECT kbp.knowledgeBaseId FROM KnowledgeBasePermission kbp WHERE kbp.userId = :userId")
    List<UUID> findKnowledgeBaseIdsByUserId(@Param("userId") UUID userId);

    /**
     * 查询指定知识库的所有权限记录
     */
    List<KnowledgeBasePermission> findByKnowledgeBaseId(UUID knowledgeBaseId);

    /**
     * 删除指定知识库的所有权限记录（级联清理）
     */
    void deleteByKnowledgeBaseId(UUID knowledgeBaseId);

    /**
     * 检查用户是否对知识库有权限
     */
    boolean existsByKnowledgeBaseIdAndUserId(UUID knowledgeBaseId, UUID userId);

    /**
     * 查询用户拥有的指定类型的权限记录
     */
    List<KnowledgeBasePermission> findByUserIdAndPermission(
            UUID userId, KnowledgeBasePermission.Permission permission);
}
