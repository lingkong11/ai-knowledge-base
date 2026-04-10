package com.ai.kb.service;

import io.minio.*;
import io.minio.errors.*;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.TimeUnit;

/**
 * MinIO 对象存储服务
 *
 * <p>封装文档的存、取、删、存在性检查等操作。
 * 所有方法内部处理 MinIO 异常，对外抛出运行时异常。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MinioService {

    private final MinioClient minioClient;
    private final com.ai.kb.config.MinioConfig minioConfig;

    /**
     * 启动时检查并创建 Bucket（如果配置了 autoCreateBucket）
     */
    @PostConstruct
    public void init() {
        if (!minioConfig.isAutoCreateBucket()) {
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
        } catch (Exception e) {
            log.error("[MinIO] Bucket 初始化失败: {}", e.getMessage(), e);
            throw new RuntimeException("MinIO Bucket 初始化失败", e);
        }
    }

    /**
     * 上传文件（字节数组）
     *
     * @param objectName 对象名称（如 documents/uuid_filename.pdf）
     * @param content    文件内容
     * @param contentType MIME 类型
     */
    public void upload(String objectName, byte[] content, String contentType) {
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

    /**
     * 下载文件
     *
     * @param objectName 对象名称
     * @return 文件字节数组
     */
    public byte[] download(String objectName) {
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
     * 获取文件流（用于大文件或流式处理）
     *
     * @param objectName 对象名称
     * @return InputStream
     */
    public InputStream getObjectStream(String objectName) {
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .build());
        } catch (Exception e) {
            log.error("[MinIO] 获取流失败: {} - {}", objectName, e.getMessage());
            throw new RuntimeException("文件流获取失败: " + objectName, e);
        }
    }

    /**
     * 删除文件
     *
     * @param objectName 对象名称
     */
    public void delete(String objectName) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .build());
            log.info("[MinIO] 删除成功: {}/{}", minioConfig.getBucket(), objectName);
        } catch (Exception e) {
            log.error("[MinIO] 删除失败: {} - {}", objectName, e.getMessage());
            // 删除失败不抛异常，避免影响主流程
        }
    }

    /**
     * 检查对象是否存在
     *
     * @param objectName 对象名称
     * @return true 如果存在
     */
    public boolean exists(String objectName) {
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(minioConfig.getBucket())
                    .object(objectName)
                    .build());
            return true;
        } catch (ErrorResponseException e) {
            if (e.response().code() == 404) {
                return false;
            }
            log.warn("[MinIO] 检查存在性失败: {} - {}", objectName, e.getMessage());
            return false;
        } catch (Exception e) {
            log.warn("[MinIO] 检查存在性异常: {} - {}", objectName, e.getMessage());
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
}
