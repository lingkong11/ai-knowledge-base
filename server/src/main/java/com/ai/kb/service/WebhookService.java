package com.ai.kb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Webhook 服务
 *
 * 支持外部系统集成，可以配置 Webhook 在以下事件触发时通知外部系统：
 * 1. 文档上传完成
 * 2. 文档处理完成
 * 3. 收到新问答
 * 4. 问答满意度评价
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${webhook.enabled:false}")
    private boolean webhookEnabled;

    @Value("${webhook.url:}")
    private String webhookUrl;

    @Value("${webhook.secret:}")
    private String webhookSecret;

    @Value("${webhook.timeout:5000}")
    private int webhookTimeout;

    /**
     * Webhook 事件类型
     */
    public enum WebhookEvent {
        DOCUMENT_UPLOADED,    // 文档上传
        DOCUMENT_PROCESSED,   // 文档处理完成
        QUESTION_ASKED,       // 收到问答
        ANSWER_GENERATED,     // 生成回答
        FEEDBACK_RECEIVED     // 收到反馈
    }

    /**
     * Webhook 事件负载
     */
    @lombok.Data
    @lombok.AllArgsConstructor
    public static class WebhookPayload {
        private String event;
        private String timestamp;
        private Map<String, Object> data;
        private String signature;
    }

    /**
     * Webhook 配置
     */
    @lombok.Data
    public static class WebhookConfig {
        private String url;
        private String secret;
        private Set<WebhookEvent> events;
        private boolean enabled;
    }

    // 存储配置的 Webhook
    private final Map<String, WebhookConfig> webhooks = new ConcurrentHashMap<>();

    /**
     * 注册 Webhook
     */
    public void registerWebhook(String id, String url, String secret, Set<WebhookEvent> events) {
        WebhookConfig config = new WebhookConfig();
        config.setUrl(url);
        config.setSecret(secret);
        config.setEvents(events);
        config.setEnabled(true);
        webhooks.put(id, config);
        log.info("[Webhook] 注册 Webhook - id:{}, url:{}, events:{}", id, url, events);
    }

    /**
     * 移除 Webhook
     */
    public void removeWebhook(String id) {
        webhooks.remove(id);
        log.info("[Webhook] 移除 Webhook - id:{}", id);
    }

    /**
     * 获取所有 Webhook 配置
     */
    public List<Map<String, Object>> getAllWebhooks() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, WebhookConfig> entry : webhooks.entrySet()) {
            WebhookConfig config = entry.getValue();
            Map<String, Object> item = new HashMap<>();
            item.put("id", entry.getKey());
            item.put("url", config.getUrl());
            item.put("events", config.getEvents());
            item.put("enabled", config.isEnabled());
            result.add(item);
        }
        return result;
    }

    /**
     * 触发 Webhook 事件（异步）
     */
    @Async
    public void triggerEvent(WebhookEvent event, Map<String, Object> data) {
        if (!webhookEnabled && webhooks.isEmpty()) {
            return;
        }

        log.info("[Webhook] 触发事件 - event:{}, data:{}", event, data);

        for (Map.Entry<String, WebhookConfig> entry : webhooks.entrySet()) {
            WebhookConfig config = entry.getValue();
            if (!config.isEnabled() || !config.getEvents().contains(event)) {
                continue;
            }

            try {
                sendWebhook(entry.getKey(), config, event, data);
            } catch (Exception e) {
                log.error("[Webhook] 发送失败 - id:{}, error:{}", entry.getKey(), e.getMessage());
            }
        }

        // 如果启用了默认 webhook 且有 URL 配置
        if (webhookEnabled && webhookUrl != null && !webhookUrl.isEmpty()) {
            WebhookConfig defaultConfig = new WebhookConfig();
            defaultConfig.setUrl(webhookUrl);
            defaultConfig.setSecret(webhookSecret);
            defaultConfig.setEnabled(true);
            defaultConfig.setEvents(Set.of(event));

            try {
                sendWebhook("default", defaultConfig, event, data);
            } catch (Exception e) {
                log.error("[Webhook] 默认 Webhook 发送失败: {}", e.getMessage());
            }
        }
    }

    /**
     * 发送 Webhook 请求
     */
    private void sendWebhook(String id, WebhookConfig config, WebhookEvent event, Map<String, Object> data) {
        long startTime = System.currentTimeMillis();

        // 构建负载
        WebhookPayload payload = new WebhookPayload(
            event.name(),
            LocalDateTime.now().toString(),
            data,
            generateSignature(config.getSecret(), event.name(), data)
        );

        // 设置请求头
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Webhook-Event", event.name());
        headers.set("X-Webhook-Signature", payload.getSignature());
        headers.set("X-Webhook-Timestamp", payload.getTimestamp());

        HttpEntity<WebhookPayload> request = new HttpEntity<>(payload, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                config.getUrl(),
                HttpMethod.POST,
                request,
                String.class
            );

            long duration = System.currentTimeMillis() - startTime;
            log.info("[Webhook] 发送成功 - id:{}, event:{}, status:{}, duration:{}ms",
                id, event, response.getStatusCode(), duration);

        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.warn("[Webhook] 发送失败 - id:{}, event:{}, error:{}, duration:{}ms",
                id, event, e.getMessage(), duration);
            throw e;
        }
    }

    /**
     * 生成签名
     */
    private String generateSignature(String secret, String event, Map<String, Object> data) {
        if (secret == null || secret.isEmpty()) {
            return "";
        }

        try {
            String content = event + objectMapper.writeValueAsString(data) + LocalDateTime.now().toString();
            String combined = secret + content;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(combined.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            return "";
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 便捷触发方法
    // ═══════════════════════════════════════════════════════════════

    /**
     * 文档上传完成时触发
     */
    public void onDocumentUploaded(String documentId, String fileName, String knowledgeBaseId) {
        Map<String, Object> data = new HashMap<>();
        data.put("documentId", documentId);
        data.put("fileName", fileName);
        data.put("knowledgeBaseId", knowledgeBaseId);
        data.put("status", "uploaded");
        triggerEvent(WebhookEvent.DOCUMENT_UPLOADED, data);
    }

    /**
     * 文档处理完成时触发
     */
    public void onDocumentProcessed(String documentId, String fileName, String knowledgeBaseId, int chunkCount) {
        Map<String, Object> data = new HashMap<>();
        data.put("documentId", documentId);
        data.put("fileName", fileName);
        data.put("knowledgeBaseId", knowledgeBaseId);
        data.put("status", "processed");
        data.put("chunkCount", chunkCount);
        triggerEvent(WebhookEvent.DOCUMENT_PROCESSED, data);
    }

    /**
     * 收到问答时触发
     */
    public void onQuestionAsked(String sessionId, String question, String knowledgeBaseId) {
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("question", question);
        data.put("knowledgeBaseId", knowledgeBaseId);
        triggerEvent(WebhookEvent.QUESTION_ASKED, data);
    }

    /**
     * 生成回答时触发
     */
    public void onAnswerGenerated(String sessionId, String question, String answer, List<String> sourceDocuments) {
        Map<String, Object> data = new HashMap<>();
        data.put("sessionId", sessionId);
        data.put("question", question);
        data.put("answer", answer);
        data.put("sourceDocuments", sourceDocuments);
        triggerEvent(WebhookEvent.ANSWER_GENERATED, data);
    }
}
