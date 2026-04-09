package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.User;
import com.ai.kb.service.KbPermissionService;
import com.ai.kb.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 智能推荐控制器
 *
 * 提供基于用户行为的智能文档推荐接口
 */
@Slf4j
@RestController
@RequestMapping("/api/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;
    private final KbPermissionService permissionService;

    /**
     * 获取知识库的热门文档推荐
     *
     * GET /api/recommendations/hot?kbId=xxx&limit=5
     */
    @GetMapping("/hot")
    public ApiResponse<List<Map<String, Object>>> getHotDocuments(
            @RequestParam UUID kbId,
            @RequestParam(defaultValue = "5") int limit,
            @AuthenticationPrincipal User user) {

        // 权限校验
        if (!permissionService.hasAccess(kbId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        log.info("[Recommendation Controller] GET /api/recommendations/hot - kb:{}, limit:{}", kbId, limit);

        List<Map<String, Object>> recommendations = recommendationService.getHotDocuments(kbId, limit);
        return ApiResponse.success(recommendations);
    }

    /**
     * 获取相关文档推荐
     *
     * GET /api/recommendations/related?docId=xxx&limit=5
     */
    @GetMapping("/related")
    public ApiResponse<List<Map<String, Object>>> getRelatedDocuments(
            @RequestParam UUID docId,
            @RequestParam(defaultValue = "5") int limit,
            @AuthenticationPrincipal User user) {

        log.info("[Recommendation Controller] GET /api/recommendations/related - doc:{}, limit:{}", docId, limit);

        List<Map<String, Object>> recommendations = recommendationService.getRelatedDocuments(docId, limit);
        return ApiResponse.success(recommendations);
    }

    /**
     * 获取个性化推荐
     *
     * GET /api/recommendations/personalized?limit=5
     */
    @GetMapping("/personalized")
    public ApiResponse<List<Map<String, Object>>> getPersonalizedRecommendations(
            @RequestParam(defaultValue = "5") int limit,
            @AuthenticationPrincipal User user) {

        log.info("[Recommendation Controller] GET /api/recommendations/personalized - user:{}, limit:{}",
                user.getUsername(), limit);

        List<Map<String, Object>> recommendations = recommendationService.getPersonalizedRecommendations(user.getId(), limit);
        return ApiResponse.success(recommendations);
    }

    /**
     * 获取全局热门文档
     *
     * GET /api/recommendations/global-hot?limit=5
     */
    @GetMapping("/global-hot")
    public ApiResponse<List<Map<String, Object>>> getGlobalHotDocuments(
            @RequestParam(defaultValue = "5") int limit) {

        log.info("[Recommendation Controller] GET /api/recommendations/global-hot - limit:{}", limit);

        List<Map<String, Object>> recommendations = recommendationService.getGlobalHotDocuments(limit);
        return ApiResponse.success(recommendations);
    }

    /**
     * 获取搜索推荐
     *
     * GET /api/recommendations/search?kbId=xxx&query=xxx&limit=5
     */
    @GetMapping("/search")
    public ApiResponse<List<Map<String, Object>>> getSearchRecommendations(
            @RequestParam UUID kbId,
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int limit,
            @AuthenticationPrincipal User user) {

        // 权限校验
        if (!permissionService.hasAccess(kbId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        log.info("[Recommendation Controller] GET /api/recommendations/search - kb:{}, query:{}", kbId, query);

        List<Map<String, Object>> recommendations = recommendationService.getSearchRecommendations(kbId, query, limit);
        return ApiResponse.success(recommendations);
    }
}
