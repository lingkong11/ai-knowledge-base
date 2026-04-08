package com.ai.kb.repository;

import com.ai.kb.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * 分类数据访问层
 */
@Repository
public interface CategoryRepository extends JpaRepository<Category, UUID> {

    /**
     * 查询用户的所有分类（按排序权重升序）
     */
    List<Category> findByOwnerIdOrderBySortOrderAsc(UUID ownerId);

    /**
     * 查询父分类下的子分类
     */
    List<Category> findByParentIdOrderBySortOrderAsc(UUID parentId);

    /**
     * 查询顶级分类
     */
    List<Category> findByOwnerIdAndParentIdIsNullOrderBySortOrderAsc(UUID ownerId);

    /**
     * 检查分类是否属于用户
     */
    boolean existsByIdAndOwnerId(UUID id, UUID ownerId);
}
