package com.ai.kb.dto;

import lombok.Data;
import java.util.List;
import java.util.UUID;

/**
 * 批量导出请求
 */
@Data
public class BatchExportRequest {
    
    /** 会话ID列表 */
    private List<UUID> sessionIds;
    
    /** 导出格式 */
    private String format;
}
