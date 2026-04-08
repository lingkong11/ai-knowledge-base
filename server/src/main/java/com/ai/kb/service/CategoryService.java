package com.ai.kb.service;

import com.ai.kb.entity.Category;
import com.ai.kb.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * 分类服务
 * 
 * 管理用户的个人知识库分类（不跨用户共享）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    /**
     * 获取用户所有分类（树形结构-flat版本）
     */
    public List<Category> getUserCategories(UUID userId) {
        return categoryRepository.findByOwnerIdOrderBySortOrderAsc(userId);
    }

    /**
     * 获取单个分类详情
     */
    public Category getById(UUID id, UUID userId) {
        Category cat = categoryRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("分类不存在"));
        if (!cat.getOwnerId().equals(userId)) {
            throw new RuntimeException("无权访问该分类");
        }
        return cat;
    }

    /**
     * 创建分类
     */
    @Transactional
    public Category create(Category category, UUID userId) {
        if (categoryRepository.findByOwnerIdOrderBySortOrderAsc(userId)
                .stream().anyMatch(c -> c.getName().equals(category.getName()))) {
            throw new RuntimeException("分类名称已存在");
        }
        category.setOwnerId(userId);
        log.info("[Category] 创建分类，name:{}，owner:{}", category.getName(), userId);
        return categoryRepository.save(category);
    }

    /**
     * 更新分类
     */
    @Transactional
    public Category update(UUID id, Category update, UUID userId) {
        Category existing = getById(id, userId);
        existing.setName(update.getName());
        existing.setParentId(update.getParentId());
        existing.setSortOrder(update.getSortOrder());
        log.info("[Category] 更新分类，id:{}，name:{}", id, update.getName());
        return categoryRepository.save(existing);
    }

    /**
     * 删除分类
     * 
     * 注意：不级联删除知识库，知识库会被置为"无分类"
     */
    @Transactional
    public void delete(UUID id, UUID userId) {
        Category cat = getById(id, userId);
        log.info("[Category] 删除分类，id:{}，name:{}", id, cat.getName());
        categoryRepository.delete(cat);
    }
}
