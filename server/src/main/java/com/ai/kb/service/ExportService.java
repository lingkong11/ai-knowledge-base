package com.ai.kb.service;

import com.ai.kb.dto.ExportedSessionData;
import com.ai.kb.entity.ChatMessage;
import com.ai.kb.entity.ChatSession;
import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.repository.ChatMessageRepository;
import com.ai.kb.repository.ChatSessionRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 会话导出服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExportService {
    
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final KnowledgeBaseRepository kbRepository;
    
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    
    /**
     * 导出单个会话
     */
    public byte[] exportSession(UUID sessionId, String format, boolean includeMetadata) {
        ChatSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        
        List<ChatMessage> messages = messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
        
        ExportedSessionData data = buildExportedData(session, messages, includeMetadata);
        
        return switch (format.toLowerCase()) {
            case "markdown", "md" -> exportAsMarkdown(data);
            case "json" -> exportAsJson(data);
            case "csv" -> exportAsCsv(data);
            default -> throw new IllegalArgumentException("不支持的导出格式: " + format);
        };
    }
    
    /**
     * 批量导出会话
     */
    public byte[] batchExport(List<UUID> sessionIds, String format) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            throw new IllegalArgumentException("会话ID列表不能为空");
        }
        
        List<ExportedSessionData> sessions = sessionIds.stream()
                .map(id -> {
                    ChatSession session = sessionRepository.findById(id)
                            .orElseThrow(() -> new IllegalArgumentException("会话不存在: " + id));
                    List<ChatMessage> messages = messageRepository.findBySessionIdOrderByCreatedAtAsc(id);
                    return buildExportedData(session, messages, true);
                })
                .collect(Collectors.toList());
        
        return switch (format.toLowerCase()) {
            case "json" -> exportBatchAsJson(sessions);
            case "markdown", "md" -> exportBatchAsMarkdown(sessions);
            default -> throw new IllegalArgumentException("批量导出仅支持 json 和 markdown 格式");
        };
    }
    
    /**
     * 构建导出数据
     */
    private ExportedSessionData buildExportedData(ChatSession session, 
                                                   List<ChatMessage> messages,
                                                   boolean includeMetadata) {
        ExportedSessionData data = new ExportedSessionData();
        data.setSessionId(session.getId());
        data.setTitle(session.getTitle());
        
        // 获取知识库名称
        kbRepository.findById(session.getKnowledgeBaseId())
                .map(KnowledgeBase::getName)
                .ifPresent(data::setKnowledgeBaseName);
        
        data.setCreatedAt(session.getCreatedAt());
        
        // 转换消息
        data.setMessages(messages.stream()
                .map(msg -> {
                    ExportedSessionData.ExportedMessage m = new ExportedSessionData.ExportedMessage();
                    m.setRole(msg.getRole());
                    m.setContent(msg.getContent());
                    m.setTimestamp(msg.getCreatedAt());
                    // 从 sources 字段提取引用来源
                    if (msg.getSources() != null && !msg.getSources().isEmpty()) {
                        try {
                            @SuppressWarnings("unchecked")
                            List<String> sources = objectMapper.readValue(msg.getSources(), List.class);
                            m.setSources(sources);
                        } catch (Exception e) {
                            // 如果不是 JSON 数组，作为单个字符串处理
                            m.setSources(List.of(msg.getSources()));
                        }
                    }
                    return m;
                })
                .collect(Collectors.toList()));
        
        // 元数据
        if (includeMetadata) {
            ExportedSessionData.SessionMetadata metadata = new ExportedSessionData.SessionMetadata();
            metadata.setMessageCount(messages.size());
            metadata.setUserMessageCount((int) messages.stream()
                    .filter(m -> "user".equals(m.getRole())).count());
            metadata.setAssistantMessageCount((int) messages.stream()
                    .filter(m -> "assistant".equals(m.getRole())).count());
            if (!messages.isEmpty()) {
                metadata.setFirstMessageAt(messages.get(0).getCreatedAt());
                metadata.setLastMessageAt(messages.get(messages.size() - 1).getCreatedAt());
            }
            data.setMetadata(metadata);
        }
        
        return data;
    }
    
    /**
     * 导出为 Markdown
     */
    private byte[] exportAsMarkdown(ExportedSessionData data) {
        StringBuilder sb = new StringBuilder();
        
        // 标题
        sb.append("# ").append(data.getTitle()).append("\n\n");
        
        // 元数据
        if (data.getKnowledgeBaseName() != null) {
            sb.append("**知识库**: ").append(data.getKnowledgeBaseName()).append("\n");
        }
        sb.append("**创建时间**: ").append(formatTime(data.getCreatedAt())).append("\n");
        
        if (data.getMetadata() != null) {
            sb.append("**消息数**: ").append(data.getMetadata().getMessageCount()).append("\n");
        }
        sb.append("\n---\n\n");
        
        // 消息内容
        for (ExportedSessionData.ExportedMessage msg : data.getMessages()) {
            String roleLabel = "user".equals(msg.getRole()) ? "👤 用户" : "🤖 助手";
            sb.append("## ").append(roleLabel).append("\n\n");
            sb.append(msg.getContent()).append("\n\n");
            
            // 引用来源
            if (msg.getSources() != null && !msg.getSources().isEmpty()) {
                sb.append("**引用来源**: ")
                        .append(String.join(", ", msg.getSources()))
                        .append("\n\n");
            }
            
            sb.append("*").append(formatTime(msg.getTimestamp())).append("*\n\n");
            sb.append("---\n\n");
        }
        
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
    
    /**
     * 导出为 JSON
     */
    private byte[] exportAsJson(ExportedSessionData data) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsBytes(data);
        } catch (Exception e) {
            throw new RuntimeException("JSON 导出失败", e);
        }
    }
    
    /**
     * 导出为 CSV
     */
    private byte[] exportAsCsv(ExportedSessionData data) {
        StringBuilder sb = new StringBuilder();
        
        // 表头
        sb.append("角色,内容,时间,引用来源\n");
        
        // 数据行
        for (ExportedSessionData.ExportedMessage msg : data.getMessages()) {
            sb.append(escapeCsv(msg.getRole())).append(",");
            sb.append(escapeCsv(msg.getContent())).append(",");
            sb.append(escapeCsv(formatTime(msg.getTimestamp()))).append(",");
            sb.append(escapeCsv(msg.getSources() != null ? 
                    String.join(";", msg.getSources()) : "")).append("\n");
        }
        
        // BOM for Excel
        byte[] bom = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
        byte[] content = sb.toString().getBytes(StandardCharsets.UTF_8);
        
        byte[] result = new byte[bom.length + content.length];
        System.arraycopy(bom, 0, result, 0, bom.length);
        System.arraycopy(content, 0, result, bom.length, content.length);
        
        return result;
    }
    
    /**
     * 批量导出为 JSON
     */
    private byte[] exportBatchAsJson(List<ExportedSessionData> sessions) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsBytes(sessions);
        } catch (Exception e) {
            throw new RuntimeException("批量 JSON 导出失败", e);
        }
    }
    
    /**
     * 批量导出为 Markdown
     */
    private byte[] exportBatchAsMarkdown(List<ExportedSessionData> sessions) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 批量导出会话\n\n");
        sb.append("**导出会话数**: ").append(sessions.size()).append("\n\n");
        sb.append("---\n\n");
        
        for (ExportedSessionData data : sessions) {
            sb.append(new String(exportAsMarkdown(data), StandardCharsets.UTF_8));
            sb.append("\n\n---\n\n");
        }
        
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
    
    /**
     * CSV 转义
     */
    private String escapeCsv(String value) {
        if (value == null) return "";
        // 替换换行符和引号
        String escaped = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", "");
        // 如果包含逗号或引号，用引号包裹
        if (escaped.contains(",") || escaped.contains("\"")) {
            escaped = "\"" + escaped + "\"";
        }
        return escaped;
    }
    
    /**
     * 格式化时间
     */
    private String formatTime(java.time.LocalDateTime time) {
        if (time == null) return "";
        return time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }
}
