package com.ai.kb.controller;

import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
import com.ai.kb.service.RAGService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * RAG问答控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class RAGController {
    
    private final RAGService ragService;
    
    /**
     * 知识问答
     * POST /api/chat/query
     * 
     * 请求体：
     * {
     *   "sessionId": "xxx",
     *   "question": "问题内容"
     * }
     */
    @PostMapping("/query")
    public ResponseEntity<ChatMessage> query(@RequestBody Map<String, String> request) {
        UUID sessionId = UUID.fromString(request.get("sessionId"));
        String question = request.get("question");
        
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        
        log.info("[时间戳:{}] [阶段:Controller] [任务:知识问答] [动作:query] - 会话:{} 问题:{}", 
            System.currentTimeMillis(), sessionId, question.substring(0, Math.min(50, question.length())));
        
        return ResponseEntity.ok(ragService.query(sessionId, question));
    }
    
    /**
     * 创建会话
     * POST /api/chat/session
     * 
     * 请求体：
     * {
     *   "knowledgeBaseId": "xxx",
     *   "title": "对话标题"
     * }
     */
    @PostMapping("/session")
    public ResponseEntity<ChatSession> createSession(@RequestBody Map<String, String> request) {
        UUID knowledgeBaseId = UUID.fromString(request.get("knowledgeBaseId"));
        String title = request.get("title");
        
        log.info("[时间戳:{}] [阶段:Controller] [任务:创建会话] [动作:create] - KB:{}", 
            System.currentTimeMillis(), knowledgeBaseId);
        
        return ResponseEntity.ok(ragService.createSession(knowledgeBaseId, title));
    }
    
    /**
     * 获取会话历史
     * GET /api/chat/session/{id}/history
     */
    @GetMapping("/session/{id}/history")
    public ResponseEntity<List<ChatMessage>> getSessionHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(ragService.getSessionHistory(id));
    }
    
    /**
     * 获取知识库的所有会话
     * GET /api/chat/sessions?knowledgeBaseId=xxx
     */
    @GetMapping("/sessions")
    public ResponseEntity<List<ChatSession>> getSessions(@RequestParam UUID knowledgeBaseId) {
        return ResponseEntity.ok(ragService.getSessions(knowledgeBaseId));
    }
    
    /**
     * 删除会话
     * DELETE /api/chat/session/{id}
     */
    @DeleteMapping("/session/{id}")
    public ResponseEntity<Void> deleteSession(@PathVariable UUID id) {
        ragService.deleteSession(id);
        return ResponseEntity.ok().build();
    }
    
    /**
     * 获取会话详情
     * GET /api/chat/session/{id}
     */
    @GetMapping("/session/{id}")
    public ResponseEntity<ChatSession> getSession(@PathVariable UUID id) {
        List<ChatSession> sessions = ragService.getSessions(null);
        return ResponseEntity.ok(sessions.stream()
            .filter(s -> s.getId().equals(id))
            .findFirst()
            .orElse(null));
    }
}