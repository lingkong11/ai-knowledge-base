package com.ai.kb.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 用户实体
 * 
 * 支持两种角色：
 * - ADMIN：系统管理员，可管理所有用户和知识库
 * - USER：普通用户，只能管理自己的知识库
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users")
public class User {

    /** 用户ID（UUID主键） */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** 用户名（唯一，用于登录） */
    @Column(nullable = false, unique = true, length = 50)
    private String username;

    /** 密码（BCrypt加密存储，绝不明文） */
    @Column(nullable = false)
    private String password;

    /** 邮箱（唯一） */
    @Column(nullable = false, unique = true, length = 100)
    private String email;

    /** 角色：ADMIN=系统管理员，USER=普通用户 */
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Role role = Role.USER;

    /** 账号状态：ENABLED=启用，DISABLED=禁用 */
    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Status status = Status.ENABLED;

    /** 创建时间 */
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 最后登录时间 */
    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    /** 用户角色枚举 */
    public enum Role {
        /** 系统管理员 */
        ADMIN,
        /** 普通用户 */
        USER
    }

    /** 账号状态枚举 */
    public enum Status {
        /** 正常启用 */
        ENABLED,
        /** 已禁用 */
        DISABLED
    }

    /** 持久化前自动设置创建时间 */
    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
