package com.ai.kb.repository;

import com.ai.kb.entity.KnowledgeBase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * 知识库数据访问层（JPA Repository）
 */
@Repository
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, UUID> {

    /**
     * 查询用户创建的所有知识库（属主视角）
     *
     * @param ownerId 用户ID
     * @return 知识库列表
     */
    List<KnowledgeBase> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    /**
     * 查询用户可访问的知识库（属主 + 被授权的）
     *
     * @param ownerId   属主ID
     * @param kbIdList  被授权的知识库ID列表
     * @return 知识库列表
     */
    @Query("SELECT kb FROM KnowledgeBase kb WHERE kb.ownerId = :ownerId " +
            "OR kb.id IN :kbIdList ORDER BY kb.updatedAt DESC")
    List<KnowledgeBase> findAccessibleKnowledgeBases(
            @Param("ownerId") UUID ownerId,
            @Param("kbIdList") List<UUID> kbIdList);

    /**
     * 查询所有知识库（Admin专用，不加权限过滤）
     */
    List<KnowledgeBase> findAllByOrderByCreatedAtDesc();

    /**
     * 检查知识库是否属于指定用户
     */
    boolean existsByIdAndOwnerId(UUID id, UUID ownerId);

    /**
     * 搜索知识库（名称模糊匹配）
     */
    Page<KnowledgeBase> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
