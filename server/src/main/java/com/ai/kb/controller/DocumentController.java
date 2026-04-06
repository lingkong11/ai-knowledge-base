package com.ai.kb.controller;

import com.ai.kb.entity.Document;
import com.ai.kb.entity.DocumentChunk;
import com.ai.kb.service.DocumentService;
import com.ai.kb.service.KnowledgeBaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 文档管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
public class DocumentController {
    
    private final DocumentService documentService;
    private final KnowledgeBaseService knowledgeBaseService;
    
    /**
     * 上传文档
     * POST /api/documents/upload
     */
    @PostMapping("/upload")
    public ResponseEntity<Document> upload(
            @RequestParam("knowledgeBaseId") UUID knowledgeBaseId,
            @RequestParam("file") MultipartFile file) {
        
        log.info("[时间戳:{}] [阶段:Controller] [任务:上传文档] [动作:upload] - KB:{} 文件:{}", 
            System.currentTimeMillis(), knowledgeBaseId, file.getOriginalFilename());
        
        if (file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }
        
        // 验证知识库存在
        knowledgeBaseService.findById(knowledgeBaseId);
        
        // 上传文档
        Document doc = documentService.upload(knowledgeBaseId, file);
        
        return ResponseEntity.ok(doc);
    }
    
    /**
     * 获取文档列表
     * GET /api/documents?knowledgeBaseId=xxx
     */
    @GetMapping
    public ResponseEntity<List<Document>> findByKnowledgeBase(@RequestParam UUID knowledgeBaseId) {
        return ResponseEntity.ok(documentService.findByKnowledgeBase(knowledgeBaseId));
    }
    
    /**
     * 获取文档详情
     * GET /api/documents/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<Document> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.findById(id));
    }
    
    /**
     * 获取文档切片列表
     * GET /api/documents/{id}/chunks
     */
    @GetMapping("/{id}/chunks")
    public ResponseEntity<List<DocumentChunk>> getChunks(@PathVariable UUID id) {
        return ResponseEntity.ok(documentService.getDocumentChunks(id));
    }
    
    /**
     * 删除文档
     * DELETE /api/documents/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        documentService.delete(id);
        return ResponseEntity.ok().build();
    }
    
    /**
     * 批量删除文档
     * POST /api/documents/batch-delete
     */
    @PostMapping("/batch-delete")
    public ResponseEntity<Map<String, Object>> batchDelete(@RequestBody Map<String, List<String>> request) {
        List<String> ids = request.get("ids");
        int successCount = 0;
        int failCount = 0;
        
        for (String idStr : ids) {
            try {
                UUID id = UUID.fromString(idStr);
                documentService.delete(id);
                successCount++;
            } catch (Exception e) {
                failCount++;
                log.error("[时间戳:{}] [阶段:Controller] [任务:批量删除] [动作:error] - ID:{} 错误:{}", 
                    System.currentTimeMillis(), idStr, e.getMessage());
            }
        }
        
        return ResponseEntity.ok(Map.of(
            "success", successCount,
            "failed", failCount,
            "total", ids.size()
        ));
    }
}