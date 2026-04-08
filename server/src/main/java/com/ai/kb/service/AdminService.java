package com.ai.kb.service;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.OperationLog;
import com.ai.kb.entity.User;
import com.ai.kb.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 管理员服务
 * 
 * 仅 ADMIN 角色可访问。
 * 功能：用户管理、知识库管理、操作日志查询、系统统计。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final OperationLogRepository operationLogRepository;

    // ═══════════════════════════════════════════════════════════════
    // 用户管理
    // ═══════════════════════════════════════════════════════════════

    /**
     * 分页查询所有用户（支持搜索）
     */
    public Page<User> listUsers(int page, int size, String keyword) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            return userRepository.findByUsernameContainingIgnoreCaseOrEmailContainingIgnoreCase(k, k, pageable);
        }
        
        return userRepository.findAll(pageable);
    }

    /**
     * 获取单个用户详情
     */
    public User getUserDetail(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));
    }

    /**
     * 禁用/启用用户
     *
     * @param userId   目标用户ID
     * @param disabled true=禁用，false=启用
     * @param adminId  操作用户ID（记录日志）
     */
    @Transactional
    public void setUserStatus(UUID userId, boolean disabled, UUID adminId) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));

        // 不能禁用自己
        if (target.getId().equals(adminId)) {
            throw new RuntimeException("不能禁用自己的账号");
        }

        // 不能禁用最后一个 ADMIN
        if (target.getRole() == User.Role.ADMIN) {
            long adminCount = userRepository.countByRole(User.Role.ADMIN);
            if (adminCount <= 1 && disabled) {
                throw new RuntimeException("不能禁用最后一个管理员账号");
            }
        }

        target.setStatus(disabled ? User.Status.DISABLED : User.Status.ENABLED);
        userRepository.save(target);
        
        log.info("[Admin] 设置用户状态，userId:{}，disabled:{}，by admin:{}", 
                userId, disabled, adminId);
    }

    /**
     * 删除用户（级联清理其知识库）
     *
     * @param userId  目标用户ID
     * @param adminId 操作用户ID
     */
    @Transactional
    public void deleteUser(UUID userId, UUID adminId) {
        if (userId.equals(adminId)) {
            throw new RuntimeException("不能删除自己的账号");
        }

        User target = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在"));

        // 级联删除该用户的所有知识库
        var userKBs = knowledgeBaseRepository.findByOwnerIdOrderByCreatedAtDesc(userId);
        for (KnowledgeBase kb : userKBs) {
            knowledgeBaseRepository.deleteById(kb.getId());
        }

        userRepository.deleteById(userId);
        log.info("[Admin] 删除用户，userId:{}，by admin:{}", userId, adminId);
    }

    // ═══════════════════════════════════════════════════════════════
    // 知识库管理（Admin视角）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取所有知识库（管理员视角，不受权限限制）
     */
    public Page<KnowledgeBase> listAllKnowledgeBases(int page, int size, String keyword) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.trim();
            return knowledgeBaseRepository.findByNameContainingIgnoreCase(k, pageable);
        }

        return knowledgeBaseRepository.findAll(pageable);
    }

    /**
     * 强制删除知识库（管理员操作，不校验权限）
     */
    @Transactional
    public void forceDeleteKnowledgeBase(UUID kbId, UUID adminId) {
        KnowledgeBase kb = knowledgeBaseRepository.findById(kbId)
                .orElseThrow(() -> new RuntimeException("知识库不存在"));

        String kbName = kb.getName();
        knowledgeBaseRepository.deleteById(kbId);
        log.info("[Admin] 强制删除知识库，KB:{}（{}），by admin:{}", kbId, kbName, adminId);
    }

    // ═══════════════════════════════════════════════════════════════
    // 操作日志
    // ═══════════════════════════════════════════════════════════════

    /**
     * 分页查询操作日志
     *
     * @param userId       按用户过滤（可选）
     * @param resourceType 按资源类型过滤（可选）
     * @param startTime   开始时间（可选）
     * @param endTime     结束时间（可选）
     */
    public Page<OperationLog> listLogs(
            int page, int size,
            UUID userId, String resourceType,
            LocalDateTime startTime, LocalDateTime endTime) {

        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return operationLogRepository.searchLogs(userId, startTime, endTime, resourceType, pageable);
    }

    // ═══════════════════════════════════════════════════════════════
    // 系统统计
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取系统统计信息
     */
    public Map<String, Object> getStats() {
        Map<String, Object> stats = new HashMap<>();

        stats.put("userCount", userRepository.count());
        stats.put("adminCount", userRepository.countByRole(User.Role.ADMIN));
        stats.put("knowledgeBaseCount", knowledgeBaseRepository.count());
        stats.put("logCount", operationLogRepository.count());

        // 最近的活跃操作（最近7天）
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        stats.put("recentLogCount",
                operationLogRepository.findByCreatedAtBetweenOrderByCreatedAtDesc(
                        weekAgo, LocalDateTime.now(), PageRequest.of(0, 1))
                        .getTotalElements());

        // 最近操作记录
        stats.put("recentLogs", operationLogRepository.findTop10ByOrderByCreatedAtDesc());

        return stats;
    }
}
