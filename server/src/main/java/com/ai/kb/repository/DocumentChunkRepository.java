package com.ai.kb.repository;

import com.ai.kb.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {
    
    List<DocumentChunk> findByDocumentId(UUID documentId);
    
    List<DocumentChunk> findByDocumentIdOrderByChunkIndex(UUID documentId);
    
    void deleteByDocumentId(UUID documentId);
    
    long countByDocumentId(UUID documentId);
}
