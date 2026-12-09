package com.ai.kb.service;

import com.ai.kb.entity.Document;
import com.ai.kb.entity.DocumentChunk;
import com.ai.kb.entity.DocumentStatus;
import com.ai.kb.repository.DocumentRepository;
import com.ai.kb.repository.DocumentChunkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.pdf.PDFParser;
import org.apache.tika.sax.BodyContentHandler;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * 文档处理服务
 * 
 * 功能：
 * 1. 文档上传
 * 2. 文档解析（PDF/Word/Excel/Markdown/TXT/HTML）
 * 3. 文档切片
 * 4. 异步向量化
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {
    
    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final EmbeddingService embeddingService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final MinioService minioService;

    private final Tika tika = new Tika();

    /**
     * 上传文档（同步保存，异步处理）
     */
    @Transactional
    public Document upload(UUID knowledgeBaseId, MultipartFile file) {
        log.info("[时间戳:{}] [阶段:Service] [任务:上传文档] [动作:upload] - 文件名:{} KB:{}", 
            System.currentTimeMillis(), file.getOriginalFilename(), knowledgeBaseId);
        
        Document doc = new Document();
        doc.setKnowledgeBaseId(knowledgeBaseId);
        doc.setFileName(file.getOriginalFilename());
        doc.setFileType(getFileType(file.getOriginalFilename()));
        doc.setFileSize(file.getSize());
        doc.setStatus(DocumentStatus.PENDING);
        
        doc = documentRepository.save(doc);
        
        // 上传原始文件到 MinIO（用于在线预览和下载）
        try {
            byte[] fileBytes = file.getBytes();
            String objectName = minioService.buildObjectName(doc.getId(), file.getOriginalFilename());
            String contentType = tika.detect(fileBytes, file.getOriginalFilename());
            minioService.upload(objectName, fileBytes, contentType != null ? contentType : "application/octet-stream");
            doc.setFilePath(objectName);  // 存储对象名称而非本地路径
            doc = documentRepository.save(doc);
            log.info("[文档上传] 原始文件已上传至 MinIO: {}", objectName);
        } catch (Exception e) {
            log.warn("[文档上传] 原始文件上传 MinIO 失败，仅保留切片数据: {}", e.getMessage());
        }
        
        // 异步处理文档
        try {
            // 将文件内容读取为字节数组，避免InputStream关闭问题
            byte[] content = file.getBytes();
            var kb = knowledgeBaseService.findByIdInternal(knowledgeBaseId);
            processDocumentAsync(doc.getId(), content, kb.getChunkSize(), kb.getChunkOverlap());
        } catch (Exception e) {
            log.error("[时间戳:{}] [阶段:Service] [任务:上传文档] [动作:error] - 文档ID:{} 错误:{}", 
                System.currentTimeMillis(), doc.getId(), e.getMessage());
            doc.setStatus(DocumentStatus.FAILED);
            doc.setErrorMessage("文件读取失败: " + e.getMessage());
            documentRepository.save(doc);
        }
        
        return doc;
    }
    
    /**
     * 异步处理文档（解析+切片+向量化）
     * 注意：@Async方法不应使用@Transactional，会导致事务传播问题
     * 切片保存使用独立的事务传播策略
     */
    @Async
    public CompletableFuture<Void> processDocumentAsync(UUID documentId, byte[] content, int chunkSize, int chunkOverlap) {
        Document doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));
        
        try {
            doc.setStatus(DocumentStatus.PROCESSING);
            documentRepository.save(doc);
            
            // 1. 解析文档内容
            InputStream inputStream = new ByteArrayInputStream(content);
            String textContent = parseDocument(inputStream);
            log.info("[时间戳:{}] [阶段:Service] [任务:解析文档] [动作:parse] - 文档ID:{} 内容长度:{}", 
                System.currentTimeMillis(), documentId, textContent.length());
            
            // 2. 切片
            List<String> chunks = splitIntoChunks(textContent, chunkSize, chunkOverlap);
            log.info("[时间戳:{}] [阶段:Service] [任务:文档切片] [动作:split] - 文档ID:{} 切片数:{}", 
                System.currentTimeMillis(), documentId, chunks.size());
            
            // 3. 保存切片
            List<DocumentChunk> savedChunks = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                DocumentChunk chunk = new DocumentChunk();
                chunk.setDocumentId(documentId);
                chunk.setChunkIndex(i);
                chunk.setContent(chunks.get(i));
                chunk.setMetadata(buildMetadata(doc, i));
                chunk.setVectorId("pending_" + UUID.randomUUID()); // 临时ID
                savedChunks.add(chunkRepository.save(chunk));
            }
            
            // 4. 异步生成向量
            for (DocumentChunk chunk : savedChunks) {
                try {
                    String vectorId = embeddingService.generateAndStoreEmbedding(
                        doc.getKnowledgeBaseId(), chunk.getId(), chunk.getContent());
                    chunk.setVectorId(vectorId);
                    chunkRepository.save(chunk);
                } catch (Exception e) {
                    log.error("[时间戳:{}] [阶段:Service] [任务:生成向量] [动作:error] - 切片ID:{} 错误:{}", 
                        System.currentTimeMillis(), chunk.getId(), e.getMessage());
                    // 继续处理其他切片
                }
            }
            
            // 5. 更新文档状态
            doc.setChunkCount(chunks.size());
            doc.setStatus(DocumentStatus.COMPLETED);
            documentRepository.save(doc);
            
            // 6. 更新知识库统计
            updateKnowledgeBaseStats(doc.getKnowledgeBaseId());
            
            log.info("[时间戳:{}] [阶段:Service] [任务:处理文档] [动作:complete] - 文档ID:{} 切片数:{}", 
                System.currentTimeMillis(), documentId, chunks.size());
            
            return CompletableFuture.completedFuture(null);
            
        } catch (Exception e) {
            log.error("[时间戳:{}] [阶段:Service] [任务:处理文档] [动作:error] - 文档ID:{} 错误:{}", 
                System.currentTimeMillis(), documentId, e.getMessage());
            
            doc.setStatus(DocumentStatus.FAILED);
            doc.setErrorMessage(e.getMessage());
            documentRepository.save(doc);
            
            return CompletableFuture.failedFuture(e);
        }
    }
    
    /**
     * 解析文档内容
     */
    private String parseDocument(InputStream inputStream) throws Exception {
        Metadata metadata = new Metadata();
        // 检测文档类型
        String detectedType = tika.detect(inputStream, metadata);
        // 重置流（detect 会消耗流）
        if (inputStream.markSupported()) {
            inputStream.reset();
        }
        
        // PDF 文件：启用字体容错模式
        if ("application/pdf".equals(detectedType)) {
            return parsePdfWithTolerance(inputStream, metadata);
        }
        
        // 其他格式：使用标准解析
        BodyContentHandler handler = new BodyContentHandler(-1);
        AutoDetectParser parser = new AutoDetectParser();
        ParseContext context = new ParseContext();
        parser.parse(inputStream, handler, metadata, context);
        return cleanContent(handler.toString());
    }

    /**
     * PDF 容错解析：跳过字体错误、加密错误等非致命问题
     * 
     * 处理常见问题：
     * - 嵌入字体 OTF 数据损坏（如 NSimSun 的 'head' table 缺失）
     * - 字体子集化不完整
     * - PDF 规范轻微违规
     */
    private String parsePdfWithTolerance(InputStream inputStream, Metadata metadata) {
        try {
            // 先尝试标准 Tika PDF 解析
            PDFParser pdfParser = new PDFParser();
            BodyContentHandler handler = new BodyContentHandler(-1);
            ParseContext context = new ParseContext();
            
            // 设置 PDFBox 容错选项
            System.setProperty("org.apache.pdfbox.rendering.UsePureJavaCmms", "true");
            
            pdfParser.parse(inputStream, handler, metadata, context);
            return cleanContent(handler.toString());
            
        } catch (Exception tikaEx) {
            log.warn("[PDF解析] Tika标准解析失败（字体等问题），尝试PDFBox直接提取: {}", tikaEx.getMessage());
            
            // 降级方案：用 PDFBox 直接提取文本，跳过字体
            try {
                PDDocument document = PDDocument.load(IOUtils.toByteArray(inputStream));
                org.apache.pdfbox.text.PDFTextStripper stripper = new org.apache.pdfbox.text.PDFTextStripper();
                String text = stripper.getText(document);
                document.close();
                return cleanContent(text);
            } catch (Exception pdfboxEx) {
                log.error("[PDF解析] PDFBox降级解析也失败: {}", pdfboxEx.getMessage());
                throw new RuntimeException("PDF文档解析失败（字体兼容性问题）: " + tikaEx.getMessage(), tikaEx);
            }
        }
    }
    
    /**
     * 清理文档内容
     */
    private String cleanContent(String content) {
        if (content == null) return "";
        
        // 移除多余的空白字符
        content = content.replaceAll("[ \\t]+", " ");
        
        // 移除过多的换行
        content = content.replaceAll("\\n{3,}", "\n\n");
        
        // 移除控制字符
        content = content.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "");
        
        return content.trim();
    }
    
    /**
     * 文档切片（按段落智能分割）
     */
    private List<String> splitIntoChunks(String content, int chunkSize, int overlap) {
        List<String> chunks = new ArrayList<>();
        
        if (content == null || content.isEmpty()) {
            return chunks;
        }
        
        // 首先按段落分割
        String[] paragraphs = content.split("\\n\\n+");
        
        StringBuilder currentChunk = new StringBuilder();
        int currentLength = 0;
        
        for (String para : paragraphs) {
            para = para.trim();
            if (para.isEmpty()) continue;
            
            // 如果单个段落超过chunkSize，进一步分割
            if (para.length() > chunkSize) {
                // 先保存当前累积的内容
                if (currentLength > 0) {
                    chunks.add(currentChunk.toString().trim());
                    currentChunk = new StringBuilder();
                    currentLength = 0;
                }
                
                // 对长段落按句子分割
                List<String> subChunks = splitLongParagraph(para, chunkSize, overlap);
                chunks.addAll(subChunks);
                continue;
            }
            
            // 检查添加当前段落后是否超过chunkSize
            if (currentLength + para.length() > chunkSize && currentLength > 0) {
                // 当前切片已满，保存
                chunks.add(currentChunk.toString().trim());
                
                // 处理重叠
                if (overlap > 0) {
                    String overlapText = getOverlapText(currentChunk.toString(), overlap);
                    currentChunk = new StringBuilder(overlapText);
                    currentLength = overlapText.length();
                } else {
                    currentChunk = new StringBuilder();
                    currentLength = 0;
                }
            }
            
            currentChunk.append(para).append("\n\n");
            currentLength += para.length() + 2;
        }
        
        // 保存最后一个切片
        if (currentLength > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        
        // 确保至少有一个切片
        if (chunks.isEmpty() && content.length() > 0) {
            chunks.add(content);
        }
        
        return chunks;
    }
    
    /**
     * 分割长段落
     */
    private List<String> splitLongParagraph(String text, int chunkSize, int overlap) {
        List<String> result = new ArrayList<>();
        
        // 按句子分割（。！？；）
        String[] sentences = text.split("(?<=[。！？；])\\s*");
        
        StringBuilder current = new StringBuilder();
        
        for (String sentence : sentences) {
            if (current.length() + sentence.length() > chunkSize) {
                if (current.length() > 0) {
                    result.add(current.toString().trim());
                    
                    // 重叠处理
                    if (overlap > 0) {
                        String overlapText = getOverlapText(current.toString(), overlap);
                        current = new StringBuilder(overlapText);
                    } else {
                        current = new StringBuilder();
                    }
                }
            }
            current.append(sentence).append(" ");
        }
        
        if (current.length() > 0) {
            result.add(current.toString().trim());
        }
        
        return result;
    }
    
    /**
     * 获取重叠文本
     */
    private String getOverlapText(String text, int overlapSize) {
        if (text.length() <= overlapSize) {
            return text;
        }
        return text.substring(text.length() - overlapSize);
    }
    
    /**
     * 构建切片元数据
     */
    private String buildMetadata(Document doc, int chunkIndex) {
        return String.format("{\"documentId\":\"%s\",\"fileName\":\"%s\",\"chunkIndex\":%d}", 
            doc.getId(), doc.getFileName(), chunkIndex);
    }
    
    /**
     * 更新知识库统计
     */
    private void updateKnowledgeBaseStats(UUID kbId) {
        try {
            long docCount = documentRepository.countByKnowledgeBaseId(kbId);
            long chunkCount = documentRepository.sumCompletedChunks(kbId);
            knowledgeBaseService.updateDocumentStats(kbId, (int) docCount, (int) chunkCount);
        } catch (Exception e) {
            log.error("[时间戳:{}] [阶段:Service] [任务:更新统计] [动作:error] - KB:{} 错误:{}", 
                System.currentTimeMillis(), kbId, e.getMessage());
        }
    }
    
    /**
     * 获取文件类型
     */
    private String getFileType(String fileName) {
        if (fileName == null) return "unknown";
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(dotIndex + 1).toLowerCase() : "unknown";
    }
    
    /**
     * 获取文档列表
     */
    public List<Document> findByKnowledgeBase(UUID knowledgeBaseId) {
        return documentRepository.findByKnowledgeBaseId(knowledgeBaseId);
    }
    
    /**
     * 获取文档详情
     */
    public Document findById(UUID documentId) {
        return documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));
    }
    
    /**
     * 删除文档（Controller已做权限校验）
     *
     * @param documentId 文档ID
     * @param userId     操作者ID（用于日志）
     */
    @Transactional
    public void delete(UUID documentId, UUID userId) {
        Document doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));

        UUID kbId = doc.getKnowledgeBaseId();

        // 删除向量
        List<DocumentChunk> chunks = chunkRepository.findByDocumentId(documentId);
        for (DocumentChunk chunk : chunks) {
            if (chunk.getVectorId() != null && !chunk.getVectorId().startsWith("pending_")) {
                try {
                    embeddingService.deleteEmbedding(kbId, chunk.getVectorId());
                } catch (Exception e) {
                    log.warn("[Doc Service] 删除向量失败，向量ID:{}，错误:{}",
                            chunk.getVectorId(), e.getMessage());
                }
            }
        }

        // 删除切片
        chunkRepository.deleteByDocumentId(documentId);

        // 删除 MinIO 中的原始文件
        if (doc.getFilePath() != null && !doc.getFilePath().isEmpty()) {
            try {
                minioService.delete(doc.getFilePath());
            } catch (Exception e) {
                log.warn("[Doc Service] 删除 MinIO 文件失败，对象名称:{}，错误:{}",
                        doc.getFilePath(), e.getMessage());
            }
        }

        // 删除文档
        documentRepository.deleteById(documentId);

        // 更新知识库统计
        updateKnowledgeBaseStats(kbId);

        log.info("[Doc Service] 删除文档，docId:{}，KB:{}，by user:{}",
                documentId, kbId, userId);
    }
    
    /**
     * 获取文档的切片
     */
    public List<DocumentChunk> getDocumentChunks(UUID documentId) {
        return chunkRepository.findByDocumentIdOrderByChunkIndex(documentId);
    }

    /**
     * 获取文档内容（文本预览）
     */
    public String getDocumentContent(UUID documentId) {
        Document doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));

        List<DocumentChunk> chunks = chunkRepository.findByDocumentIdOrderByChunkIndex(documentId);
        
        if (chunks.isEmpty()) {
            return "文档切片为空，请等待异步处理完成";
        }

        // 拼接所有切片内容用于预览
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            content.append("【切片 ").append(i + 1).append("】\n");
            content.append(chunks.get(i).getContent()).append("\n\n");
        }
        
        return content.toString();
    }

    /**
     * 获取文档原始内容（二进制）
     * 
     * 优先从 MinIO 获取原始文件（PDF/Office 等需要原始格式才能预览），
     * 如果 MinIO 中不存在则降级返回切片拼接的纯文本。
     */
    public byte[] getDocumentRawContent(UUID documentId) {
        Document doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));
        
        // 优先从 MinIO 获取原始文件
        if (doc.getFilePath() != null && !doc.getFilePath().isEmpty()) {
            try {
                // filePath 现在存储的是 MinIO 对象名称（如 documents/uuid_filename.pdf）
                return minioService.download(doc.getFilePath());
            } catch (Exception e) {
                log.warn("[文档预览] MinIO 原始文件获取失败，降级为切片内容: {}", e.getMessage());
            }
        }
        
        // 降级：拼接所有切片内容（纯文本，非 PDF 原始格式）
        List<DocumentChunk> chunks = chunkRepository.findByDocumentIdOrderByChunkIndex(documentId);
        
        if (chunks.isEmpty()) {
            return "文档切片为空，请等待异步处理完成".getBytes(StandardCharsets.UTF_8);
        }

        StringBuilder content = new StringBuilder();
        for (DocumentChunk chunk : chunks) {
            content.append(chunk.getContent()).append("\n\n");
        }
        
        return content.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 搜索文档（按文件名）
     */
    public List<Document> search(UUID knowledgeBaseId, String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return documentRepository.findByKnowledgeBaseId(knowledgeBaseId);
        }
        return documentRepository.searchByFileName(knowledgeBaseId, keyword.trim());
    }

    /**
     * 获取文档统计
     */
    public Map<String, Object> getStats(UUID knowledgeBaseId) {
        long total = documentRepository.countByKnowledgeBaseId(knowledgeBaseId);
        List<Object[]> statusCounts = documentRepository.countByStatusGrouped(knowledgeBaseId);

        Map<String, Long> statusMap = new HashMap<>();
        for (Object[] row : statusCounts) {
            // 聚合查询返回枚举（converter autoApply），兼容驱动返回字符串的方言
            DocumentStatus status = row[0] instanceof DocumentStatus ds
                    ? ds : DocumentStatus.fromDb(String.valueOf(row[0]));
            Long count = ((Number) row[1]).longValue();
            statusMap.put(status.name(), count);
        }

        return Map.of(
                "total", total,
                "processing", statusMap.getOrDefault(DocumentStatus.PROCESSING.name(), 0L),
                "indexed", statusMap.getOrDefault(DocumentStatus.COMPLETED.name(), 0L),
                "failed", statusMap.getOrDefault(DocumentStatus.FAILED.name(), 0L)
        );
    }
}