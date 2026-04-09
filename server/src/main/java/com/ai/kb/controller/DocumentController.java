package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.Document;
import com.ai.kb.entity.DocumentChunk;
import com.ai.kb.entity.User;
import com.ai.kb.service.DocumentService;
import com.ai.kb.service.KbPermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 文档管理控制器
 * 
 * 所有接口需登录认证。
 * 权限规则：
 * - 上传文档：需 EDITOR 权限
 * - 查询文档：需 ACCESS 权限
 * - 删除文档：需 EDITOR 权限（通过 DocumentService 处理）
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final DocumentService documentService;
    private final KbPermissionService permissionService;

    /**
     * 上传文档
     * 
     * POST /api/documents/upload
     * 需 EDITOR 权限
     */
    @PostMapping("/upload")
    public ResponseEntity<ApiResponse<Document>> upload(
            @RequestParam("knowledgeBaseId") UUID knowledgeBaseId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User user) {

        if (file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }

        // 权限校验：需编辑权限
        if (!permissionService.isEditor(knowledgeBaseId, user.getId())) {
            throw new RuntimeException("无上传权限，请联系知识库管理员授权");
        }

        log.info("[Doc Controller] POST /api/documents/upload - user:{}, KB:{}, file:{}",
                user.getUsername(), knowledgeBaseId, file.getOriginalFilename());

        Document doc = documentService.upload(knowledgeBaseId, file);
        return ResponseEntity.ok(ApiResponse.success(doc));
    }

    /**
     * 获取知识库下的所有文档
     * 
     * GET /api/documents?knowledgeBaseId=xxx
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<Document>>> findByKnowledgeBase(
            @RequestParam UUID knowledgeBaseId,
            @AuthenticationPrincipal User user) {

        if (!permissionService.hasAccess(knowledgeBaseId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        List<Document> docs = documentService.findByKnowledgeBase(knowledgeBaseId);
        return ResponseEntity.ok(ApiResponse.success(docs));
    }

    /**
     * 获取文档详情
     * 
     * GET /api/documents/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Document>> findById(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        Document doc = documentService.findById(id);

        if (!permissionService.hasAccess(doc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该文档");
        }

        return ResponseEntity.ok(ApiResponse.success(doc));
    }

    /**
     * 获取文档切片列表
     * 
     * GET /api/documents/{id}/chunks
     */
    @GetMapping("/{id}/chunks")
    public ResponseEntity<ApiResponse<List<DocumentChunk>>> getChunks(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        Document doc = documentService.findById(id);

        if (!permissionService.hasAccess(doc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该文档");
        }

        List<DocumentChunk> chunks = documentService.getDocumentChunks(id);
        return ResponseEntity.ok(ApiResponse.success(chunks));
    }

    /**
     * 删除文档（需编辑权限）
     * 
     * DELETE /api/documents/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        Document doc = documentService.findById(id);

        if (!permissionService.isEditor(doc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无删除权限");
        }

        documentService.delete(id, user.getId());
        return ResponseEntity.ok(ApiResponse.success());
    }

    /**
     * 文档预览（返回文本内容）
     * 
     * GET /api/documents/{id}/preview
     */
    @GetMapping("/{id}/preview")
    public ResponseEntity<ApiResponse<String>> preview(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        Document doc = documentService.findById(id);

        if (!permissionService.hasAccess(doc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该文档");
        }

        String content = documentService.getDocumentContent(id);
        return ResponseEntity.ok(ApiResponse.success(content));
    }

    /**
     * 获取文档原始内容（用于在线预览）
     * 
     * GET /api/documents/{id}/content
     */
    @GetMapping("/{id}/content")
    public ResponseEntity<byte[]> getContent(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        Document doc = documentService.findById(id);

        if (!permissionService.hasAccess(doc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该文档");
        }

        byte[] content = documentService.getDocumentRawContent(id);
        
        // 根据文件类型设置 Content-Type
        String contentType = determineContentType(doc.getFileType());
        
        return ResponseEntity.ok()
                .header("Content-Type", contentType)
                .header("Content-Disposition", buildContentDisposition(doc.getFileName()))
                .body(content);
    }

    /**
     * 构建支持中文文件名的 Content-Disposition 头（RFC 5987）
     */
    private String buildContentDisposition(String filename) {
        String encodedName = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return "inline; filename=\"" + encodedName + "\"; filename*=UTF-8''" + encodedName;
    }

    /**
     * 根据文件类型确定 Content-Type
     */
    private String determineContentType(String fileType) {
        if (fileType == null) return "application/octet-stream";
        
        return switch (fileType.toLowerCase()) {
            case "pdf" -> "application/pdf";
            case "txt", "text" -> "text/plain; charset=UTF-8";
            case "md", "markdown" -> "text/markdown; charset=UTF-8";
            case "json" -> "application/json";
            case "xml" -> "application/xml";
            case "html", "htm" -> "text/html";
            case "css" -> "text/css";
            case "js" -> "application/javascript";
            default -> "application/octet-stream";
        };
    }

    /**
     * 批量删除文档（需编辑权限）
     * 
     * POST /api/documents/batch-delete
     */
    @PostMapping("/batch-delete")
    public ResponseEntity<ApiResponse<Map<String, Object>>> batchDelete(
            @RequestBody Map<String, Object> request,
            @AuthenticationPrincipal User user) {

        @SuppressWarnings("unchecked")
        List<String> idList = (List<String>) request.get("ids");
        if (idList == null || idList.isEmpty()) {
            throw new IllegalArgumentException("请选择要删除的文档");
        }

        // 批量权限校验（取第一个文档校验知识库权限）
        String firstId = idList.get(0);
        Document firstDoc = documentService.findById(UUID.fromString(firstId));

        if (!permissionService.isEditor(firstDoc.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无批量删除权限");
        }

        int successCount = 0;
        int failCount = 0;
        for (String idStr : idList) {
            try {
                documentService.delete(UUID.fromString(idStr), user.getId());
                successCount++;
            } catch (Exception e) {
                failCount++;
                log.error("[Doc Controller] 批量删除失败，id:{}, error:{}", idStr, e.getMessage());
            }
        }

        Map<String, Object> result = Map.of(
                "success", successCount,
                "failed", failCount,
                "total", idList.size()
        );
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    /**
     * 搜索文档（按文件名）
     * 
     * GET /api/documents/search?knowledgeBaseId=xxx&keyword=xxx
     */
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<Document>>> search(
            @RequestParam UUID knowledgeBaseId,
            @RequestParam String keyword,
            @AuthenticationPrincipal User user) {

        if (!permissionService.hasAccess(knowledgeBaseId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        List<Document> docs = documentService.search(knowledgeBaseId, keyword);
        return ResponseEntity.ok(ApiResponse.success(docs));
    }

    /**
     * 获取文档统计信息
     * 
     * GET /api/documents/stats?knowledgeBaseId=xxx
     */
    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats(
            @RequestParam UUID knowledgeBaseId,
            @AuthenticationPrincipal User user) {

        if (!permissionService.hasAccess(knowledgeBaseId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        Map<String, Object> stats = documentService.getStats(knowledgeBaseId);
        return ResponseEntity.ok(ApiResponse.success(stats));
    }
}
