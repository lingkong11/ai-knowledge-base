package com.ai.kb.dto;

import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 导出会话数据（内部使用）
 */
@Data
public class ExportedSessionData {
    
    /** 会话ID */
    private UUID sessionId;
    
    /** 会话标题 */
    private String title;
    
    /** 知识库名称 */
    private String knowledgeBaseName;
    
    /** 创建时间 */
    private LocalDateTime createdAt;
    
    /** 消息列表 */
    private List<ExportedMessage> messages;
    
    /** 元数据 */
    private SessionMetadata metadata;
    
    @Data
    public static class ExportedMessage {
        private String role;  // user, assistant
        private String content;
        private LocalDateTime timestamp;
        private List<String> sources;  // 引用的文档
    }
    
    @Data
    public static class SessionMetadata {
        private int messageCount;
        private int userMessageCount;
        private int assistantMessageCount;
        private LocalDateTime firstMessageAt;
        private LocalDateTime lastMessageAt;
    }
}
