package com.ai.kb.dto;

import lombok.Data;
import java.util.UUID;

/**
 * 会话导出请求
 */
@Data
public class ExportSessionRequest {
    
    /** 会话ID */
    private UUID sessionId;
    
    /** 导出格式：markdown, json, csv */
    private String format;
    
    /** 是否包含元数据 */
    private Boolean includeMetadata = true;
}
