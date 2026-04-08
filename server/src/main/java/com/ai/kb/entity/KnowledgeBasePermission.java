package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 知识库权限实体
 * 
 * 管理知识库的非属主访问权限。
 * 属主权限（ownerId）在 KnowledgeBase.ownerId 字段中管理，
 * 此表仅管理 EDITOR 和 VIEWER 权限。
 * 
 * 权限类型：
 * - EDITOR：可上传文档、编辑知识库配置，不可删除
 * - VIEWER：仅可查看文档列表和进行问答，不可修改
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "knowledge_base_permission",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"knowledge_base_id", "user_id"}))
public class KnowledgeBasePermission {

    /** 权限记录ID */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 知识库ID */
    @Column(name = "knowledge_base_id", nullable = false)
    private UUID knowledgeBaseId;

    /** 被授权用户ID */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** 权限类型：EDITOR / VIEWER */
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Permission permission;

    /** 授权时间 */
    @Column(name = "granted_at", nullable = false)
    private LocalDateTime grantedAt;

    /** 授权人ID（由谁授予） */
    @Column(name = "granted_by")
    private UUID grantedBy;

    /** 权限类型枚举 */
    public enum Permission {
        /** 编辑者：可上传文档和修改知识库 */
        EDITOR,
        /** 查看者：仅可查看和问答 */
        VIEWER
    }

    @PrePersist
    public void prePersist() {
        this.grantedAt = LocalDateTime.now();
    }
}
