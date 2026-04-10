package com.ai.kb.config;

import io.minio.MinioClient;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 对象存储配置
 *
 * <p>从 application.yml 的 minio.* 前缀读取配置，
 * 创建 MinioClient Bean 供全局注入。</p>
 *
 * <p>本地开发默认连接 localhost:9000，
 * 生产环境通过环境变量 MINIO_ENDPOINT 覆盖。</p>
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "minio")
public class MinioConfig {

    /** MinIO 服务地址，如 http://localhost:9000 */
    private String endpoint = "http://localhost:9000";

    /** 访问密钥（AK） */
    private String accessKey = "minioadmin";

    /** 密钥（SK） */
    private String secretKey = "minioadmin123";

    /** 存储桶名称 */
    private String bucket = "knowledge-base";

    /** 启动时是否自动创建 Bucket */
    private boolean autoCreateBucket = true;

    /**
     * 创建 MinioClient Bean
     */
    @Bean
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }
}
