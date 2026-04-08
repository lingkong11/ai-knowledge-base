package com.ai.kb.repository;

import com.ai.kb.entity.OperationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 操作日志数据访问层
 */
@Repository
public interface OperationLogRepository extends JpaRepository<OperationLog, UUID> {

    /**
     * 分页查询所有日志（倒序）
     */
    Page<OperationLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /**
     * 查询指定用户的操作日志
     */
    Page<OperationLog> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    /**
     * 查询指定时间范围的日志
     */
    Page<OperationLog> findByCreatedAtBetweenOrderByCreatedAtDesc(
            LocalDateTime start, LocalDateTime end, Pageable pageable);

    /**
     * 查询指定资源类型的操作日志
     */
    Page<OperationLog> findByResourceTypeOrderByCreatedAtDesc(
            String resourceType, Pageable pageable);

    /**
     * 复杂条件查询（用户+时间范围+类型）
     */
    @Query("SELECT ol FROM OperationLog ol WHERE " +
            "(:userId IS NULL OR ol.userId = :userId) AND " +
            "(:startTime IS NULL OR ol.createdAt >= :startTime) AND " +
            "(:endTime IS NULL OR ol.createdAt <= :endTime) AND " +
            "(:resourceType IS NULL OR ol.resourceType = :resourceType) " +
            "ORDER BY ol.createdAt DESC")
    Page<OperationLog> searchLogs(
            @Param("userId") UUID userId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime,
            @Param("resourceType") String resourceType,
            Pageable pageable);

    /**
     * 获取最近N条操作记录（Dashboard用）
     */
    List<OperationLog> findTop10ByOrderByCreatedAtDesc();
}
