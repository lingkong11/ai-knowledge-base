package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 知识库实体
 */
@Data
@Entity
@Table(name = "knowledge_base")
public class KnowledgeBase {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    
    @Column(nullable = false)
    private String name;
    
    @Column(columnDefinition = "TEXT")
    private String description;
    
    @Column(name = "embedding_model")
    private String embeddingModel = "text-embedding-ada-002";
    
    @Column(name = "chunk_size")
    private Integer chunkSize = 500;
    
    @Column(name = "chunk_overlap")
    private Integer chunkOverlap = 50;
    
    @Column(length = 20)
    private String status = "ACTIVE"; // ACTIVE/INACTIVE/PROCESSING
    
    @Column(name = "document_count")
    private Integer documentCount = 0;
    
    @Column(name = "chunk_count")
    private Integer chunkCount = 0;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }
    
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
