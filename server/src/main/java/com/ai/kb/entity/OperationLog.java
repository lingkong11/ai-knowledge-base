package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 操作日志实体
 * 
 * 记录用户在系统中的关键操作，供管理员审计使用。
 * 通过 LogAspect AOP 自动记录（切面拦截所有 @LogOperation 注解的方法）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "operation_log", indexes = {
        @Index(name = "idx_oplog_user", columnList = "user_id"),
        @Index(name = "idx_oplog_created", columnList = "created_at")
})
public class OperationLog {

    /** 日志ID */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 操作者用户ID */
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** 操作者用户名（冗余存储，避免查表） */
    @Column(name = "username", nullable = false)
    private String username;

    /** 操作类型（对应 Controller 方法名） */
    @Column(nullable = false, length = 50)
    private String action;

    /** 资源类型（KnowledgeBase/Document/Session等） */
    @Column(name = "resource_type", length = 50)
    private String resourceType;

    /** 资源ID（操作的具体资源） */
    @Column(name = "resource_id")
    private UUID resourceId;

    /** 操作描述（中文，如"创建知识库"、"删除文档"） */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** 请求方法（GET/POST/PUT/DELETE） */
    @Column(name = "http_method", length = 10)
    private String httpMethod;

    /** 请求路径 */
    @Column(name = "request_path", length = 255)
    private String requestPath;

    /** 请求参数（脱敏后的JSON，敏感字段屏蔽） */
    @Column(name = "request_params", columnDefinition = "TEXT")
    private String requestParams;

    /** 操作结果：SUCCESS / FAIL */
    @Column(nullable = false, length = 20)
    private String result = "SUCCESS";

    /** 错误信息（失败时记录） */
    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    /** 客户端IP */
    @Column(name = "client_ip", length = 50)
    private String clientIp;

    /** User-Agent */
    @Column(name = "user_agent", length = 500)
    private String userAgent;

    /** 操作时间 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
