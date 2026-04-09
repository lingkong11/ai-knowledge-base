package com.ai.kb.controller;

import com.ai.kb.dto.ApiResponse;
import com.ai.kb.dto.BatchExportRequest;
import com.ai.kb.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 会话导出控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/export")
@RequiredArgsConstructor
public class ExportController {
    
    private final ExportService exportService;
    
    /**
     * 导出单个会话
     */
    @PostMapping("/session/{sessionId}")
    public void exportSession(
            @PathVariable UUID sessionId,
            @RequestParam(defaultValue = "markdown") String format,
            @RequestParam(defaultValue = "true") boolean includeMetadata,
            HttpServletResponse response) throws IOException {
        
        log.info("导出会话: sessionId={}, format={}", sessionId, format);
        
        byte[] content = exportService.exportSession(sessionId, format, includeMetadata);
        
        String filename = generateFilename(sessionId.toString(), format);
        String contentType = getContentType(format);
        
        response.setContentType(contentType);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, 
                "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + filename);
        response.setContentLength(content.length);
        
        response.getOutputStream().write(content);
        response.getOutputStream().flush();
    }
    
    /**
     * 批量导出会话
     */
    @PostMapping("/batch")
    public void batchExport(
            @RequestBody BatchExportRequest request,
            HttpServletResponse response) throws IOException {
        
        log.info("批量导出会话: count={}, format={}", 
                request.getSessionIds().size(), request.getFormat());
        
        byte[] content = exportService.batchExport(
                request.getSessionIds(), request.getFormat());
        
        String filename = URLEncoder.encode("sessions_" + System.currentTimeMillis() + "." + getExtension(request.getFormat()), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String contentType = getContentType(request.getFormat());
        
        response.setContentType(contentType);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, 
                "attachment; filename=\"" + filename + "\"; filename*=UTF-8''" + filename);
        response.setContentLength(content.length);
        
        response.getOutputStream().write(content);
        response.getOutputStream().flush();
    }
    
    /**
     * 获取支持的导出格式
     */
    @GetMapping("/formats")
    public ApiResponse<String[]> getSupportedFormats() {
        return ApiResponse.success(new String[]{"markdown", "json", "csv"});
    }
    
    /**
     * 生成文件名
     */
    private String generateFilename(String name, String format) {
        String ext = getExtension(format);
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return encoded + "." + ext;
    }
    
    /**
     * 获取文件扩展名
     */
    private String getExtension(String format) {
        return switch (format.toLowerCase()) {
            case "markdown", "md" -> "md";
            case "json" -> "json";
            case "csv" -> "csv";
            default -> "txt";
        };
    }
    
    /**
     * 获取 Content-Type
     */
    private String getContentType(String format) {
        return switch (format.toLowerCase()) {
            case "markdown", "md" -> "text/markdown; charset=UTF-8";
            case "json" -> MediaType.APPLICATION_JSON_VALUE;
            case "csv" -> "text/csv; charset=UTF-8";
            default -> MediaType.TEXT_PLAIN_VALUE;
        };
    }
}
