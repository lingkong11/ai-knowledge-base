package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.Category;
import com.ai.kb.entity.User;
import com.ai.kb.service.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * 分类管理控制器
 * 
 * 用户个人知识库分类的 CRUD。
 * GET /api/categories（列表）
 * POST /api/categories（创建）
 * PUT /api/categories/{id}（更新）
 * DELETE /api/categories/{id}（删除）
 */
@Slf4j
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 获取当前用户的分类列表
     * GET /api/categories
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<Category>>> list(
            @AuthenticationPrincipal User user) {
        List<Category> categories = categoryService.getUserCategories(user.getId());
        return ResponseEntity.ok(ApiResponse.success(categories));
    }

    /**
     * 获取分类详情
     * GET /api/categories/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Category>> getById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {
        Category cat = categoryService.getById(id, user.getId());
        return ResponseEntity.ok(ApiResponse.success(cat));
    }

    /**
     * 创建分类
     * POST /api/categories
     */
    @PostMapping
    public ResponseEntity<ApiResponse<Category>> create(
            @Valid @RequestBody Category category,
            @AuthenticationPrincipal User user) {
        log.info("[Category API] POST /api/categories，user:{}，name:{}",
                user.getUsername(), category.getName());
        Category created = categoryService.create(category, user.getId());
        return ResponseEntity.ok(ApiResponse.success(created));
    }

    /**
     * 更新分类
     * PUT /api/categories/{id}
     */
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Category>> update(
            @PathVariable UUID id,
            @Valid @RequestBody Category category,
            @AuthenticationPrincipal User user) {
        Category updated = categoryService.update(id, category, user.getId());
        return ResponseEntity.ok(ApiResponse.success(updated));
    }

    /**
     * 删除分类
     * DELETE /api/categories/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {
        log.info("[Category API] DELETE /api/categories/{}，user:{}", id, user.getUsername());
        categoryService.delete(id, user.getId());
        return ResponseEntity.ok(ApiResponse.success());
    }
}
