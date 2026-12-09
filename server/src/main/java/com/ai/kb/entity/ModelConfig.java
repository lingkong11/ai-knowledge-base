package com.ai.kb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Data;

import java.time.LocalDateTime;

/** 系统级模型配置，固定单行（id=1）。密钥列存密文。 */
@Data
@Entity
@Table(name = "model_config")
public class ModelConfig {

    @Id
    private Long id = 1L;

    @Column(length = 32)
    private String llmProvider = "deepseek";
    @Column(length = 512)
    private String llmApiUrl;
    @Column(length = 128)
    private String llmModel;
    @Column(length = 512)
    private String llmApiKeyEncrypted;

    @Column(length = 32)
    private String embeddingProvider = "openai";
    @Column(length = 512)
    private String embeddingApiUrl;
    @Column(length = 128)
    private String embeddingModel;
    @Column(length = 512)
    private String embeddingApiKeyEncrypted;

    private Integer embeddingDimension = 1536;
    private Integer ragTopK = 5;
    private LocalDateTime updatedAt;

    /** 请求体专用：明文密钥仅在更新时传入，不持久化。 */
    @Transient
    private String llmApiKey;

    @Transient
    private String embeddingApiKey;
}
