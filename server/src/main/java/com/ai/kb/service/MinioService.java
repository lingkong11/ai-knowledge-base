package com.ai.kb.service;

import io.minio.*;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.TimeUnit;

/**
 * MinIO 对象存储服务
 *
 * <p>封装文档的存、取、删、存在性检查等操作。
 * 支持文件系统降级模式（MinIO 不可用时自动启用）。
 * 所有方法内部处理 MinIO 异常，对外抛出运行时异常。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MinioService {

    private final MinioClient minioClient;
    private final com.ai.kb.config.MinioConfig minioConfig;

    /** 是否启用文件系统降级模式（MinIO 连接失败时自动启用） */
    private volatile boolean useFileSystemFallback = true;

    /** 文件系统降级模式的数据目录 */
    private static final String FALLBACK_DATA_DIR = "D:\\QClaw_workspace\\code\\ai-knowledge-base\\minio-data";

    /**
     * 启动时检查 MinIO 可用性，失败则启用文件系统降级模式
     */
    @PostConstruct
    public void init() {
        if (!minioConfig.isAutoCreateBucket()) {
            useFileSystemFallback = true;
            log.warn("[MinIO] 自动创建 Bucket 已禁用，启用文件系统降级模式");
            return;
        }
        try {
            String bucket = minioConfig.getBucket();
            boolean exists = minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("[MinIO] Bucket '{}' 创建成功", bucket);
            } else {
                log.info("[MinIO] Bucket '{}' 已存在", bucket);
            }
            // MinIO 连接成功
            useFileSystemFallback = false;
            log.info("[MinIO] 连接成功，使用 MinIO 存储模式");
        } catch (Exception e) {
            log.warn("[MinIO] 连接失败，启用文件系统降级模式: {}", e.getMessage());
            useFileSystemFallback = true;
            // 确保降级目录存在
            try {
                Files.createDirectories(Paths.get(FALLBACK_DATA_DIR));
            } catch (IOException ex) {
                log.error("[MinIO] 无法创建降级目录: {}", ex.getMessage());
            }
        }
    }

    /**
     * 判断当前是否使用文件系统降级模式
     */
    public boolean isFallbackMode() {
        return useFileSystemFallback;
    }

    /**
     * 上传文件（字节数组）
     *
     * @param objectName 对象名称（如 documents/uuid_filename.pdf）
     * @param content    文件内容
     * @param contentType MIME 类型
     */
    public void upload(String objectName, byte[] content, String contentType) {
        if (useFileSystemFallback) {
            uploadToFileSystem(objectName, content);
        } else {
            try (InputStream stream = new ByteArrayInputStream(content)) {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(minioConfig.getBucket())
                        .object(objectName)
                        .stream(stream, content.length, -1)
                        .contentType(contentType)
                        .build());
                log.info("[MinIO] 上传成功: {}/{}", minioConfig.getBucket(), objectName);
            } catch (Exception e) {
                log.error("[MinIO] 上传失败: {} - {}", objectName, e.getMessage());
                throw new RuntimeException("文件上传失败: " + objectName, e);
            }
        }
    }

    /**
     * 下载文件
     *
     * @param objectName 对象名称
     * @return 文件字节数组
     */
    public byte[] download(String objectName) {
        if (useFileSystemFallback) {
            return downloadFromFileSystem(objectName);
        }
        try (InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                .bucket(minioConfig.getBucket())
                .object(objectName)
                .build())) {
            return stream.readAllBytes();
        } catch (Exception e) {
            log.error("[MinIO] 下载失败: {} - {}", objectName, e.getMessage());
            throw new RuntimeException("文件下载失败: " + objectName, e);
        }
    }

    /**
     * 删除文件
     *
     * @param objectName 对象名称
     */
    public void delete(String objectName) {
        if (useFileSystemFallback) {
            deleteFromFileSystem(objectName);
            return;
        }
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .build());
            log.info("[MinIO] 删除成功: {}/{}", minioConfig.getBucket(), objectName);
        } catch (Exception e) {
            log.error("[MinIO] 删除失败: {} - {}", objectName, e.getMessage());
        }
    }

    /**
     * 检查对象是否存在
     *
     * @param objectName 对象名称
     * @return true 如果存在
     */
    public boolean exists(String objectName) {
        if (useFileSystemFallback) {
            return existsInFileSystem(objectName);
        }
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .build());
            return true;
        } catch (Exception e) {
            log.warn("[MinIO] 检查存在性失败: {} - {}", objectName, e.getMessage());
            return false;
        }
    }

    /**
     * 生成预签名 URL（用于临时访问，如下载链接）
     *
     * @param objectName 对象名称
     * @param expiryHours 有效期（小时）
     * @return 预签名 URL
     */
    public String getPresignedUrl(String objectName, int expiryHours) {
        if (useFileSystemFallback) {
            // 文件系统模式下返回本地文件路径
            return "file:///" + FALLBACK_DATA_DIR.replace("\\", "/") + "/" + objectName;
        }
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .expiry(expiryHours, TimeUnit.HOURS)
                    .build());
        } catch (Exception e) {
            log.error("[MinIO] 生成预签名URL失败: {} - {}", objectName, e.getMessage());
            throw new RuntimeException("预签名URL生成失败", e);
        }
    }

    /**
     * 构建对象名称
     *
     * @param docId   文档ID
     * @param filename 原始文件名
     * @return 规范的对象名称
     */
    public String buildObjectName(java.util.UUID docId, String filename) {
        // 清理文件名中的特殊字符，避免路径遍历
        String safeName = filename.replaceAll("[^a-zA-Z0-9._-]", "_");
        return String.format("documents/%s_%s", docId.toString(), safeName);
    }

    // ==================== 文件系统降级模式实现 ====================

    private Path getFallbackPath(String objectName) {
        // 将 objectName 中的 "/" 转换为系统路径分隔符
        String sanitized = objectName.replace("/", File.separator);
        return Paths.get(FALLBACK_DATA_DIR, sanitized);
    }

    private void uploadToFileSystem(String objectName, byte[] content) {
        try {
            Path path = getFallbackPath(objectName);
            Files.createDirectories(path.getParent());
            Files.write(path, content);
            log.info("[MinIO-FS] 上传成功: {}", path);
        } catch (IOException e) {
            log.error("[MinIO-FS] 上传失败: {} - {}", objectName, e.getMessage());
            throw new RuntimeException("文件上传失败: " + objectName, e);
        }
    }

    private byte[] downloadFromFileSystem(String objectName) {
        try {
            Path path = getFallbackPath(objectName);
            return Files.readAllBytes(path);
        } catch (IOException e) {
            log.error("[MinIO-FS] 下载失败: {} - {}", objectName, e.getMessage());
            throw new RuntimeException("文件下载失败: " + objectName, e);
        }
    }

    private void deleteFromFileSystem(String objectName) {
        try {
            Path path = getFallbackPath(objectName);
            Files.deleteIfExists(path);
            log.info("[MinIO-FS] 删除成功: {}", path);
        } catch (IOException e) {
            log.error("[MinIO-FS] 删除失败: {} - {}", objectName, e.getMessage());
        }
    }

    private boolean existsInFileSystem(String objectName) {
        return Files.exists(getFallbackPath(objectName));
    }
}