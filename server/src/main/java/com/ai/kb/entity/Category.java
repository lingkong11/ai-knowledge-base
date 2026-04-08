package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 知识库分类实体
 * 
 * 用于知识库的多级分组管理。
 * 示例：技术文档 / 产品文档 / 运营文档
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "category")
public class Category {

    /** 分类ID */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 分类名称 */
    @Column(nullable = false, length = 50)
    private String name;

    /** 父分类ID（顶级分类为 null） */
    @Column(name = "parent_id")
    private UUID parentId;

    /** 排序权重（数字越小越靠前） */
    @Column(name = "sort_order")
    private Integer sortOrder = 0;

    /** 所属用户ID（个人分类，不共享） */
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** 创建时间 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
