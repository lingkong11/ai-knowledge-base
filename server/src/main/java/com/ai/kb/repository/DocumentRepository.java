package com.ai.kb.repository;

import com.ai.kb.entity.Document;
import com.ai.kb.entity.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface DocumentRepository extends JpaRepository<Document, UUID> {
    
    List<Document> findByKnowledgeBaseId(UUID knowledgeBaseId);
    
    List<Document> findByKnowledgeBaseIdAndStatus(UUID knowledgeBaseId, DocumentStatus status);
    
    long countByKnowledgeBaseId(UUID knowledgeBaseId);

    /**
     * 按文件名模糊搜索（知识库内）
     */
    @Query("SELECT d FROM Document d WHERE d.knowledgeBaseId = :kbId " +
           "AND LOWER(d.fileName) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    List<Document> searchByFileName(@Param("kbId") UUID kbId, @Param("keyword") String keyword);

    /**
     * 按文件类型筛选
     */
    List<Document> findByKnowledgeBaseIdAndFileType(UUID knowledgeBaseId, String fileType);

    /**
     * 按状态和知识库统计
     */
    @Query("SELECT d.status, COUNT(d) FROM Document d WHERE d.knowledgeBaseId = :kbId GROUP BY d.status")
    List<Object[]> countByStatusGrouped(@Param("kbId") UUID kbId);

    /**
     * 聚合已完成任务切片数，避免在 Java 内存遍历全部文档。
     * COALESCE 保证空知识库返回 0 而非 null。
     */
    @Query("SELECT COALESCE(SUM(d.chunkCount), 0) FROM Document d " +
           "WHERE d.knowledgeBaseId = :kbId AND d.status = com.ai.kb.entity.DocumentStatus.COMPLETED")
    long sumCompletedChunks(@Param("kbId") UUID kbId);
}
