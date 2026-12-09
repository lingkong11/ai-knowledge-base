package com.ai.kb.controller;

import com.ai.kb.ai.LlmClient;
import com.ai.kb.dto.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 模型连通性测试端点（非流式）。
 *
 * 用于验证当前配置的 LLM 供应商是否可正常交互，不写聊天记录、不做 RAG 检索。
 */
@RestController
@RequestMapping("/api/test-model")
@RequiredArgsConstructor
public class TestModelController {

    private final LlmClient llmClient;

    /** 请求体：prompt 必填且不超过 4000 字符。 */
    public record ChatRequest(
            @NotBlank(message = "prompt 不能为空")
            @Size(max = 4000, message = "prompt 不能超过 4000 字符")
            String prompt) {
    }

    /** 响应体。 */
    public record ChatResponse(String answer, String provider, String model) {
    }

    /**
     * POST /api/test-model/chat
     *
     * 以当前生效的供应商与模型进行一次非流式对话。
     */
    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<ChatResponse>> chat(@Valid @RequestBody ChatRequest request) {
        try {
            String answer = llmClient.chat(request.prompt());
            ChatResponse data = new ChatResponse(answer, llmClient.provider(), llmClient.model());
            return ResponseEntity.ok(ApiResponse.success(data));
        } catch (Exception e) {
            return ResponseEntity.ok(ApiResponse.error(502, "模型调用失败: " + e.getMessage()));
        }
    }
}
