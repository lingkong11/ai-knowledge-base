package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
import com.ai.kb.entity.User;
import com.ai.kb.service.KbPermissionService;
import com.ai.kb.service.RAGService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;

/**
 * RAG 问答控制器
 * 
 * 所有接口需登录认证，且用户需对知识库有访问权限。
 * 
 * 注意：
 * - 会话（Session）的 sessionId 由 RAGService 管理（无需额外鉴权）
 * - 权限校验在 RAGService.createSession 中通过 knowledgeBaseId 完成
 */
@Slf4j
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class RAGController {

    private final RAGService ragService;
    private final KbPermissionService permissionService;

    // ═══════════════════════════════════════════════════════════════
    // 会话管理
    // ═══════════════════════════════════════════════════════════════

    /**
     * 创建问答会话
     * 
     * POST /api/chat/session
     * Body: { "knowledgeBaseId": "xxx", "title": "对话标题" }
     */
    @PostMapping("/session")
    public ResponseEntity<ApiResponse<ChatSession>> createSession(
            @RequestBody Map<String, String> request,
            @AuthenticationPrincipal User user) {

        UUID knowledgeBaseId = UUID.fromString(request.get("knowledgeBaseId"));
        String title = request.get("title");

        log.info("[Chat Controller] POST /api/chat/session - user:{}, KB:{}",
                user.getUsername(), knowledgeBaseId);

        ChatSession session = ragService.createSession(knowledgeBaseId, title, user.getId());
        return ResponseEntity.ok(ApiResponse.success(session));
    }

    /**
     * 获取知识库的所有会话列表
     * 
     * GET /api/chat/sessions?knowledgeBaseId=xxx
     */
    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<List<ChatSession>>> getSessions(
            @RequestParam UUID knowledgeBaseId,
            @AuthenticationPrincipal User user) {

        // 权限校验
        if (!permissionService.hasAccess(knowledgeBaseId, user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        List<ChatSession> sessions = ragService.getSessions(knowledgeBaseId);
        return ResponseEntity.ok(ApiResponse.success(sessions));
    }

    /**
     * 获取会话详情
     * 
     * GET /api/chat/session/{id}
     */
    @GetMapping("/session/{id}")
    public ResponseEntity<ApiResponse<ChatSession>> getSession(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        ChatSession session = ragService.getSessionById(id);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }

        // 校验权限
        if (!permissionService.hasAccess(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该会话");
        }

        return ResponseEntity.ok(ApiResponse.success(session));
    }

    /**
     * 获取会话消息历史
     * 
     * GET /api/chat/session/{id}/history
     */
    @GetMapping("/session/{id}/history")
    public ResponseEntity<ApiResponse<List<ChatMessage>>> getSessionHistory(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        ChatSession session = ragService.getSessionById(id);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }

        // 校验权限
        if (!permissionService.hasAccess(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该会话");
        }

        List<ChatMessage> history = ragService.getSessionHistory(id);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    /**
     * 删除会话
     * 
     * DELETE /api/chat/session/{id}
     */
    @DeleteMapping("/session/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteSession(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {

        ChatSession session = ragService.getSessionById(id);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }

        // 权限校验：属主或会话创建者可删除（暂时用 isEditor 判断，v2优化）
        if (!permissionService.isEditor(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权限删除该会话");
        }

        ragService.deleteSession(id);
        return ResponseEntity.ok(ApiResponse.success());
    }

    // ═══════════════════════════════════════════════════════════════
    // RAG 问答
    // ═══════════════════════════════════════════════════════════════

    /**
     * 知识问答（RAG 检索增强生成）
     * 
     * POST /api/chat/query
     * Body: { "sessionId": "xxx", "question": "问题内容" }
     */
    @PostMapping("/query")
    public ResponseEntity<ApiResponse<ChatMessage>> query(
            @RequestBody Map<String, String> request,
            @AuthenticationPrincipal User user) {

        UUID sessionId = UUID.fromString(request.get("sessionId"));
        String question = request.get("question");

        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }

        // 校验会话权限
        ChatSession session = ragService.getSessionById(sessionId);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }

        if (!permissionService.hasAccess(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        log.info("[Chat Controller] POST /api/chat/query - user:{}, session:{}",
                user.getUsername(), sessionId);

        ChatMessage response = ragService.query(sessionId, question);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * 流式知识问答（SSE）
     * 
     * POST /api/chat/stream-query
     * Body: { "sessionId": "xxx", "question": "问题内容" }
     * 
     * 返回SSE流：
     * - event: start - 开始
     * - event: chunk - 逐字返回内容
     * - event: sources - 返回来源文档
     * - event: done - 完成
     */
    @PostMapping("/stream-query")
    public ResponseEntity<Void> streamQuery(
            @RequestBody Map<String, String> request,
            @AuthenticationPrincipal User user,
            SseEmitter emitter) {

        UUID sessionId = UUID.fromString(request.get("sessionId"));
        String question = request.get("question");

        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }

        // 校验会话权限
        ChatSession session = ragService.getSessionById(sessionId);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }

        if (!permissionService.hasAccess(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该知识库");
        }

        log.info("[Chat Controller] POST /api/chat/stream-query - user:{}, session:{}",
                user.getUsername(), sessionId);

        // 流式处理
        ragService.streamQuery(sessionId, question, new RAGService.StreamCallback() {
            @Override
            public void onChunk(String chunk) {
                try {
                    emitter.send(SseEmitter.event().name("chunk").data(chunk));
                } catch (Exception e) {
                    log.warn("[SSE] 发送chunk失败: {}", e.getMessage());
                }
            }

            @Override
            public void onSources(List<Map<String, Object>> sources) {
                try {
                    String sourcesJson = "{\"sources\":" + sources.size() + "}";
                    emitter.send(SseEmitter.event().name("sources").data(sourcesJson));
                } catch (Exception e) {
                    log.warn("[SSE] 发送sources失败: {}", e.getMessage());
                }
            }

            @Override
            public void onComplete(String fullAnswer) {
                try {
                    emitter.send(SseEmitter.event().name("done").data(fullAnswer));
                    emitter.complete();
                } catch (Exception e) {
                    log.error("[SSE] 完成时失败: {}", e.getMessage());
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(String error) {
                try {
                    emitter.send(SseEmitter.event().name("error").data(error));
                    emitter.complete();
                } catch (Exception e) {
                    log.error("[SSE] 发送错误失败: {}", e.getMessage());
                    emitter.completeWithError(new RuntimeException(error));
                }
            }
        });

        return ResponseEntity.ok().build();
    }

    /**
     * 多知识库联合问答（SSE 流式）
     *
     * POST /api/chat/multi-kb-query
     * Body: { "knowledgeBaseIds": ["xxx", "yyy"], "question": "问题内容" }
     */
    @PostMapping("/multi-kb-query")
    public ResponseEntity<Void> multiKbQuery(
            @RequestBody Map<String, Object> request,
            @AuthenticationPrincipal User user,
            SseEmitter emitter) {

        @SuppressWarnings("unchecked")
        List<String> kbIdStrs = (List<String>) request.get("knowledgeBaseIds");
        String question = (String) request.get("question");

        if (kbIdStrs == null || kbIdStrs.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一个知识库");
        }

        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }

        // 转换并校验权限
        List<UUID> kbIds = new ArrayList<>();
        for (String kbIdStr : kbIdStrs) {
            UUID kbId = UUID.fromString(kbIdStr);
            if (!permissionService.hasAccess(kbId, user.getId())) {
                throw new RuntimeException("无权访问知识库: " + kbId);
            }
            kbIds.add(kbId);
        }

        log.info("[Chat Controller] POST /api/chat/multi-kb-query - user:{}, kbs:{}",
                user.getUsername(), kbIds);

        // 流式处理
        ragService.streamMultiKbQuery(kbIds, question, new RAGService.StreamCallback() {
            @Override
            public void onChunk(String chunk) {
                try {
                    emitter.send(SseEmitter.event().name("chunk").data(chunk));
                } catch (Exception e) {
                    log.warn("[SSE MultiKB] 发送chunk失败: {}", e.getMessage());
                }
            }

            @Override
            public void onSources(List<Map<String, Object>> sources) {
                try {
                    String sourcesJson = "{\"sources\":" + sources.size() + "}";
                    emitter.send(SseEmitter.event().name("sources").data(sourcesJson));
                } catch (Exception e) {
                    log.warn("[SSE MultiKB] 发送sources失败: {}", e.getMessage());
                }
            }

            @Override
            public void onComplete(String fullAnswer) {
                try {
                    emitter.send(SseEmitter.event().name("done").data(fullAnswer));
                    emitter.complete();
                } catch (Exception e) {
                    log.error("[SSE MultiKB] 完成时失败: {}", e.getMessage());
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(String error) {
                try {
                    emitter.send(SseEmitter.event().name("error").data(error));
                    emitter.complete();
                } catch (Exception e) {
                    log.error("[SSE MultiKB] 发送错误失败: {}", e.getMessage());
                    emitter.completeWithError(new RuntimeException(error));
                }
            }
        });

        return ResponseEntity.ok().build();
    }
}
