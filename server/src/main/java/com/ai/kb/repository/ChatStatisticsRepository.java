package com.ai.kb.repository;

import com.ai.kb.entity.ChatStatistics;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface ChatStatisticsRepository extends JpaRepository<ChatStatistics, UUID> {
    
    /**
     * 统计指定时间范围内的问答数量
     */
    @Query("SELECT COUNT(c) FROM ChatStatistics c WHERE c.createdAt BETWEEN :start AND :end")
    Long countByCreatedAtBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    
    /**
     * 统计指定时间范围内未解答的问题数量
     */
    @Query("SELECT COUNT(c) FROM ChatStatistics c WHERE c.createdAt BETWEEN :start AND :end AND c.isAnswered = false")
    Long countUnansweredByCreatedAtBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    
    /**
     * 按天统计问答数量（用于趋势图）
     */
    @Query(value = """
        SELECT DATE(c.created_at) as date, COUNT(*) as count 
        FROM chat_statistics c 
        WHERE c.created_at BETWEEN :start AND :end 
        GROUP BY DATE(c.created_at) 
        ORDER BY date
        """, nativeQuery = true)
    List<Object[]> countByDay(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);
    
    /**
     * 获取高频问题 Top N
     */
    @Query(value = """
        SELECT c.question, COUNT(*) as count 
        FROM chat_statistics c 
        WHERE c.created_at BETWEEN :start AND :end 
        GROUP BY c.question 
        ORDER BY count DESC 
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> findTopQuestions(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end, @Param("limit") int limit);
    
    /**
     * 获取知识库问答热度 Top N
     */
    @Query(value = """
        SELECT c.knowledge_base_id, kb.name, COUNT(*) as count 
        FROM chat_statistics c 
        LEFT JOIN knowledge_bases kb ON c.knowledge_base_id = kb.id
        WHERE c.created_at BETWEEN :start AND :end 
        GROUP BY c.knowledge_base_id, kb.name 
        ORDER BY count DESC 
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> findTopKnowledgeBases(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end, @Param("limit") int limit);
    
    /**
     * 获取文档引用热度 Top N
     */
    @Query(value = """
        SELECT 
            CAST(jsonb_array_elements_text(c.source_document_ids::jsonb) AS UUID) as doc_id,
            d.file_name,
            COUNT(*) as count 
        FROM chat_statistics c 
        JOIN documents d ON CAST(jsonb_array_elements_text(c.source_document_ids::jsonb) AS UUID) = d.id
        WHERE c.created_at BETWEEN :start AND :end 
        GROUP BY doc_id, d.file_name 
        ORDER BY count DESC 
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> findTopDocuments(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end, @Param("limit") int limit);
    
    /**
     * 获取指定知识库的统计
     */
    List<ChatStatistics> findByKnowledgeBaseIdAndCreatedAtBetween(
        UUID knowledgeBaseId, LocalDateTime start, LocalDateTime end);

    // ═══════════════════════════════════════════════════════════════
    // 推荐相关查询
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取知识库热门文档（被引用次数最多）
     * 返回格式: [documentId(String), quoteCount(Long)]
     */
    @Query(value = """
        SELECT 
            TRIM(BOTH '"' FROM CAST(jsonb_array_elements_text(c.source_document_ids::jsonb) AS VARCHAR)) as document_id,
            COUNT(*) as quote_count
        FROM chat_statistics c
        WHERE c.knowledge_base_id = :kbId
            AND c.source_document_ids IS NOT NULL
            AND c.source_document_ids != '[]'
        GROUP BY document_id
        ORDER BY quote_count DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> findHotDocuments(@Param("kbId") UUID knowledgeBaseId, @Param("limit") int limit);

    /**
     * 获取全局热门文档
     * 返回格式: [documentId(String), quoteCount(Long)]
     */
    @Query(value = """
        SELECT 
            TRIM(BOTH '"' FROM CAST(jsonb_array_elements_text(c.source_document_ids::jsonb) AS VARCHAR)) as document_id,
            COUNT(*) as quote_count
        FROM chat_statistics c
        WHERE c.source_document_ids IS NOT NULL
            AND c.source_document_ids != '[]'
        GROUP BY document_id
        ORDER BY quote_count DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> findGlobalHotDocuments(@Param("limit") int limit);

    /**
     * 获取用户常访问的知识库
     */
    @Query(value = """
        SELECT c.knowledge_base_id
        FROM chat_statistics c
        WHERE c.user_id = :userId
        GROUP BY c.knowledge_base_id
        ORDER BY COUNT(*) DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<UUID> findFrequentKnowledgeBases(@Param("userId") UUID userId, @Param("limit") int limit);
}
