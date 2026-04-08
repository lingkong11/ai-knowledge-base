package com.ai.kb.repository;

import com.ai.kb.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * 用户数据访问层（JPA Repository）
 */
@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    /**
     * 根据用户名查找用户（登录时使用）
     *
     * @param username 用户名
     * @return 用户对象（若不存在则返回 null）
     */
    Optional<User> findByUsername(String username);

    /**
     * 根据邮箱查找用户（注册时检查重复）
     *
     * @param email 邮箱
     * @return 用户对象
     */
    Optional<User> findByEmail(String email);

    /**
     * 检查用户名是否已存在
     *
     * @param username 用户名
     * @return true=已存在
     */
    boolean existsByUsername(String username);

    /**
     * 检查邮箱是否已存在
     *
     * @param email 邮箱
     * @return true=已存在
     */
    boolean existsByEmail(String email);

    /**
     * 统计指定角色的用户数量
     *
     * @param role 用户角色
     * @return 数量
     */
    long countByRole(User.Role role);

    /**
     * 分页搜索用户（用户名或邮箱模糊匹配）
     */
    Page<User> findByUsernameContainingIgnoreCaseOrEmailContainingIgnoreCase(
            String username, String email, Pageable pageable);
}
