package com.ai.kb.repository;

import com.ai.kb.entity.KnowledgeBase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, UUID> {
    
    List<KnowledgeBase> findByStatus(String status);
    
    List<KnowledgeBase> findByStatusIn(List<String> statuses);
}
