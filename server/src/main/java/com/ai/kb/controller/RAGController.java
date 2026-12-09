package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
import com.ai.kb.entity.User;
import com.ai.kb.service.KbPermissionService;
import com.ai.kb.service.RAGService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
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
    private final ObjectMapper objectMapper;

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

        ChatSession session = requireAccessibleSession(id, user);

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

        requireAccessibleSession(id, user);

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

        requireAccessibleSession(id, user);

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

        requireAccessibleSession(sessionId, user);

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
    @PostMapping(value = "/stream-query", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamQuery(
            @RequestBody Map<String, String> request,
            @AuthenticationPrincipal User user) {

        UUID sessionId = UUID.fromString(request.get("sessionId"));
        String question = request.get("question");
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        requireAccessibleSession(sessionId, user);

        log.info("[Chat Controller] POST /api/chat/stream-query - user:{}, session:{}",
                user.getUsername(), sessionId);
        return buildEmitter(emitter -> ragService.streamQuery(sessionId, question, emitter));
    }

    /** SseEmitter 必须作为返回值由 Spring 建立流；参数注入不会生效。 */
    private SseEmitter buildEmitter(java.util.function.Consumer<RAGService.StreamCallback> runner) {
        SseEmitter emitter = new SseEmitter(120_000L);
        RAGService.StreamCallback callback = new RAGService.StreamCallback() {
            private void send(String event, Object payload) {
                try {
                    emitter.send(SseEmitter.event()
                            .name(event)
                            .data(objectMapper.writeValueAsString(payload)));
                } catch (Exception e) {
                    log.warn("[SSE] 发送 {} 失败: {}", event, e.getMessage());
                }
            }

            @Override
            public void onStart(String messageId, String sessionId) {
                send("start", Map.of("messageId", messageId, "sessionId",
                        sessionId == null ? "" : sessionId));
            }

            @Override
            public void onSources(List<Map<String, Object>> sources) {
                send("sources", Map.of("sources", sources));
            }

            @Override
            public void onChunk(String text) {
                send("chunk", Map.of("text", text));
            }

            @Override
            public void onDone(String messageId, int promptTokens, int completionTokens) {
                send("done", Map.of("messageId", messageId,
                        "usage", Map.of("promptTokens", promptTokens,
                                        "completionTokens", completionTokens)));
                emitter.complete();
            }

            @Override
            public void onError(String code, String message) {
                send("error", Map.of("code", code, "message", message));
                emitter.complete();
            }
        };
        emitter.onTimeout(() -> {
            log.warn("[SSE] 客户端超时");
            emitter.complete();
        });
        emitter.onError(e -> log.warn("[SSE] 客户端断开: {}", e.getMessage()));
        try {
            runner.accept(callback);
        } catch (Exception e) {
            callback.onError("STREAM_INIT_ERROR", e.getMessage() == null ? "初始化失败" : e.getMessage());
        }
        return emitter;
    }

    /**
     * 多知识库联合问答（SSE 流式）
     *
     * POST /api/chat/multi-kb-query
     * Body: { "knowledgeBaseIds": ["xxx", "yyy"], "question": "问题内容" }
     */
    @PostMapping(value = "/multi-kb-query", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter multiKbQuery(
            @RequestBody Map<String, Object> request,
            @AuthenticationPrincipal User user) {

        @SuppressWarnings("unchecked")
        List<String> kbIdStrs = (List<String>) request.get("knowledgeBaseIds");
        String question = (String) request.get("question");
        if (kbIdStrs == null || kbIdStrs.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一个知识库");
        }
        if (question == null || question.trim().isEmpty()) {
            throw new IllegalArgumentException("问题不能为空");
        }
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
        return buildEmitter(emitter -> ragService.streamMultiKbQuery(kbIds, question, emitter));
    }

    /**
     * 单次加载会话并完成访问控制，避免 Controller 与 Service 各查一次。
     */
    private ChatSession requireAccessibleSession(UUID sessionId, User user) {
        ChatSession session = ragService.getSessionById(sessionId);
        if (session == null) {
            throw new RuntimeException("会话不存在");
        }
        if (!permissionService.hasAccess(session.getKnowledgeBaseId(), user.getId())) {
            throw new RuntimeException("无权访问该会话");
        }
        return session;
    }
}
