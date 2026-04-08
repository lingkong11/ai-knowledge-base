package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 知识库实体
 * 
 * 核心实体：用户上传文档、管理切片、进行RAG问答的基本单元。
 * 每个知识库属于一个用户（ownerId），可通过 KbPermission 授权给其他用户。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "knowledge_base")
public class KnowledgeBase {

    /** 知识库ID（UUID主键） */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 知识库名称 */
    @Column(nullable = false)
    private String name;

    /** 知识库描述 */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** 所属用户ID（创建者，即属主） */
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** 所属分类ID（可选） */
    @Column(name = "category_id")
    private UUID categoryId;

    /** Embedding模型名称 */
    @Column(name = "embedding_model")
    private String embeddingModel = "text-embedding-ada-002";

    /** 切片大小（字符数） */
    @Column(name = "chunk_size")
    private Integer chunkSize = 500;

    /** 切片重叠大小（字符数） */
    @Column(name = "chunk_overlap")
    private Integer chunkOverlap = 50;

    /** 知识库状态：ACTIVE=活跃，INACTIVE=停用 */
    @Column(length = 20)
    private String status = "ACTIVE";

    /** 文档数量（冗余字段，避免JOIN查询） */
    @Column(name = "document_count")
    private Integer documentCount = 0;

    /** 切片总数（冗余字段） */
    @Column(name = "chunk_count")
    private Integer chunkCount = 0;

    /** 创建时间 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 最后更新时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** 持久化前自动设置创建时间 */
    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    /** 更新前自动更新时间戳 */
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
