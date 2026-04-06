package com.ai.kb.controller;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.service.KnowledgeBaseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

/**
 * 知识库管理控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeBaseController {
    
    private final KnowledgeBaseService knowledgeBaseService;
    
    /**
     * 获取所有知识库
     * GET /api/knowledge
     */
    @GetMapping
    public ResponseEntity<List<KnowledgeBase>> findAll() {
        return ResponseEntity.ok(knowledgeBaseService.findAll());
    }
    
    /**
     * 获取活跃知识库
     * GET /api/knowledge/active
     */
    @GetMapping("/active")
    public ResponseEntity<List<KnowledgeBase>> findActive() {
        return ResponseEntity.ok(knowledgeBaseService.findActive());
    }
    
    /**
     * 获取知识库详情
     * GET /api/knowledge/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<KnowledgeBase> findById(@PathVariable UUID id) {
        return ResponseEntity.ok(knowledgeBaseService.findById(id));
    }
    
    /**
     * 创建知识库
     * POST /api/knowledge
     */
    @PostMapping
    public ResponseEntity<KnowledgeBase> create(@RequestBody KnowledgeBase kb) {
        log.info("[时间戳:{}] [阶段:Controller] [任务:创建知识库] [动作:create] - 名称:{}", 
            System.currentTimeMillis(), kb.getName());
        return ResponseEntity.ok(knowledgeBaseService.create(kb));
    }
    
    /**
     * 更新知识库
     * PUT /api/knowledge/{id}
     */
    @PutMapping("/{id}")
    public ResponseEntity<KnowledgeBase> update(@PathVariable UUID id, @RequestBody KnowledgeBase kb) {
        return ResponseEntity.ok(knowledgeBaseService.update(id, kb));
    }
    
    /**
     * 删除知识库
     * DELETE /api/knowledge/{id}
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        knowledgeBaseService.delete(id);
        return ResponseEntity.ok().build();
    }
}
