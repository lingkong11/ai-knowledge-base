package com.ai.kb.repository;

import com.ai.kb.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface DocumentRepository extends JpaRepository<Document, UUID> {
    
    List<Document> findByKnowledgeBaseId(UUID knowledgeBaseId);
    
    List<Document> findByKnowledgeBaseIdAndStatus(UUID knowledgeBaseId, String status);
    
    long countByKnowledgeBaseId(UUID knowledgeBaseId);
}
