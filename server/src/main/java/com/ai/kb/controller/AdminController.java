package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.entity.OperationLog;
import com.ai.kb.entity.User;
import com.ai.kb.service.AdminService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * 管理员控制器
 *
 * 所有接口需 ADMIN 角色。
 * 提供用户管理、知识库管理、操作日志、系统统计功能。
 */
@Slf4j
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    // ═══════════════════════════════════════════════════════════════
    // 系统统计
    // ═══════════════════════════════════════════════════════════════

    /**
     * 获取系统统计信息
     * GET /api/admin/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats(
            @AuthenticationPrincipal User admin) {

        log.debug("[Admin] GET /api/admin/stats，by:{}", admin.getUsername());
        Map<String, Object> stats = adminService.getStats();
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    // ═══════════════════════════════════════════════════════════════
    // 用户管理
    // ═══════════════════════════════════════════════════════════════

    /**
     * 分页查询用户列表
     * GET /api/admin/users?page=0&size=10&keyword=xxx
     */
    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Page<User>>> listUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @AuthenticationPrincipal User admin) {

        log.debug("[Admin] GET /api/admin/users，by:{}", admin.getUsername());
        Page<User> users = adminService.listUsers(page, size, keyword);
        return ResponseEntity.ok(ApiResponse.success(users));
    }

    /**
     * 获取用户详情
     * GET /api/admin/users/{id}
     */
    @GetMapping("/users/{id}")
    public ResponseEntity<ApiResponse<User>> getUserDetail(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin) {

        log.debug("[Admin] GET /api/admin/users/{}，by:{}", id, admin.getUsername());
        User user = adminService.getUserDetail(id);
        return ResponseEntity.ok(ApiResponse.success(user));
    }

    /**
     * 启用/禁用用户
     * PUT /api/admin/users/{id}/status
     * Body: { "disabled": true/false }
     */
    @PutMapping("/users/{id}/status")
    public ResponseEntity<ApiResponse<Void>> setUserStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, Boolean> body,
            @AuthenticationPrincipal User admin) {

        boolean disabled = body.getOrDefault("disabled", false);
        log.info("[Admin] PUT /api/admin/users/{}/status，disabled:{}，by:{}",
                id, disabled, admin.getUsername());

        adminService.setUserStatus(id, disabled, admin.getId());
        return ResponseEntity.ok(ApiResponse.success());
    }

    /**
     * 删除用户（级联删除其知识库）
     * DELETE /api/admin/users/{id}
     */
    @DeleteMapping("/users/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteUser(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin) {

        log.info("[Admin] DELETE /api/admin/users/{}，by:{}", id, admin.getUsername());
        adminService.deleteUser(id, admin.getId());
        return ResponseEntity.ok(ApiResponse.success());
    }

    // ═══════════════════════════════════════════════════════════════
    // 知识库管理（Admin视角）
    // ═══════════════════════════════════════════════════════════════

    /**
     * 分页查询所有知识库
     * GET /api/admin/knowledge?page=0&size=10&keyword=xxx
     */
    @GetMapping("/knowledge")
    public ResponseEntity<ApiResponse<Page<KnowledgeBase>>> listAllKnowledgeBases(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @AuthenticationPrincipal User admin) {

        log.debug("[Admin] GET /api/admin/knowledge，by:{}", admin.getUsername());
        Page<KnowledgeBase> kbs = adminService.listAllKnowledgeBases(page, size, keyword);
        return ResponseEntity.ok(ApiResponse.success(kbs));
    }

    /**
     * 强制删除知识库（不校验属主权限）
     * DELETE /api/admin/knowledge/{id}
     */
    @DeleteMapping("/knowledge/{id}")
    public ResponseEntity<ApiResponse<Void>> forceDeleteKnowledgeBase(
            @PathVariable UUID id,
            @AuthenticationPrincipal User admin) {

        log.info("[Admin] DELETE /api/admin/knowledge/{}，by:{}", id, admin.getUsername());
        adminService.forceDeleteKnowledgeBase(id, admin.getId());
        return ResponseEntity.ok(ApiResponse.success());
    }

    // ═══════════════════════════════════════════════════════════════
    // 操作日志
    // ═══════════════════════════════════════════════════════════════

    /**
     * 分页查询操作日志
     * GET /api/admin/logs?page=0&size=20&userId=xxx&resourceType=xxx&startTime=xxx&endTime=xxx
     */
    @GetMapping("/logs")
    public ResponseEntity<ApiResponse<Page<OperationLog>>> listLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
            @AuthenticationPrincipal User admin) {

        log.debug("[Admin] GET /api/admin/logs，by:{}", admin.getUsername());
        Page<OperationLog> logs = adminService.listLogs(
                page, size, userId, resourceType, startTime, endTime);
        return ResponseEntity.ok(ApiResponse.success(logs));
    }
}
