package com.ai.kb.service;

import com.ai.kb.config.ProviderPreset;
import com.ai.kb.entity.ModelConfig;
import com.ai.kb.repository.ModelConfigRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;

/** 模型配置中心：DB 覆盖环境变量，密钥 AES-GCM 加密存储，GET 只返回掩码。 */
@Slf4j
@Service
public class ModelConfigService {

    private final ModelConfigRepository repository;

    @Value("${jwt.secret:ai-kb-local-secret-change-me}")
    private String masterSecret;

    @Value("${EMBEDDING_API_KEY:}")
    private String envEmbeddingKey;
    @Value("${EMBEDDING_API_URL:}")
    private String envEmbeddingUrl;
    @Value("${EMBEDDING_MODEL:}")
    private String envEmbeddingModel;
    @Value("${EMBEDDING_PROVIDER:}")
    private String envEmbeddingProvider;
    @Value("${LLM_API_KEY:}")
    private String envLlmKey;
    @Value("${LLM_API_URL:}")
    private String envLlmUrl;
    @Value("${LLM_MODEL:}")
    private String envLlmModel;
    @Value("${LLM_PROVIDER:}")
    private String envLlmProvider;

    private volatile ModelConfig cache;

    public ModelConfigService(ModelConfigRepository repository) {
        this.repository = repository;
    }

    /** 返回当前配置的副本，缓存未命中时从 DB/环境变量初始化。 */
    public ModelConfig current() {
        ModelConfig result = cache;
        if (result == null) {
            synchronized (this) {
                result = cache;
                if (result == null) {
                    result = repository.findById(1L).orElseGet(this::defaults);
                    cache = result;
                }
            }
        }
        return copy(result);
    }

    private ModelConfig defaults() {
        ModelConfig c = new ModelConfig();
        String llmProvider = valueOr(envLlmProvider, "deepseek");
        ProviderPreset.Llm llm = ProviderPreset.llm(llmProvider);
        c.setLlmProvider(llmProvider);
        c.setLlmApiUrl(valueOr(envLlmUrl, llm.url()));
        c.setLlmModel(valueOr(envLlmModel, llm.model()));

        String embProvider = valueOr(envEmbeddingProvider, "openai");
        ProviderPreset.Emb emb = ProviderPreset.embedding(embProvider);
        c.setEmbeddingProvider(embProvider);
        c.setEmbeddingApiUrl(valueOr(envEmbeddingUrl, emb.url()));
        c.setEmbeddingModel(valueOr(envEmbeddingModel, emb.model()));
        c.setEmbeddingDimension(emb.dimension());
        c.setRagTopK(5);
        c.setLlmApiKeyEncrypted(envLlmKey == null || envLlmKey.isBlank() ? null : encrypt(envLlmKey));
        c.setEmbeddingApiKeyEncrypted(envEmbeddingKey == null || envEmbeddingKey.isBlank() ? null : encrypt(envEmbeddingKey));
        return c;
    }

    private String valueOr(String configured, String fallback) {
        return configured == null || configured.isBlank() ? fallback : configured;
    }

    /** 解密后的密钥；未配置返回空串。 */
    public String llmKey() {
        return decrypt(current().getLlmApiKeyEncrypted());
    }

    public String embeddingKey() {
        return decrypt(current().getEmbeddingApiKeyEncrypted());
    }

    @Transactional
    public void update(ModelConfig request) {
        ModelConfig current = repository.findById(1L).orElseGet(this::defaults);
        if (request.getLlmProvider() != null) {
            current.setLlmProvider(request.getLlmProvider());
            ProviderPreset.Llm preset = ProviderPreset.llm(request.getLlmProvider());
            current.setLlmApiUrl(request.getLlmApiUrl() != null ? request.getLlmApiUrl() : preset.url());
            current.setLlmModel(request.getLlmModel() != null ? request.getLlmModel() : preset.model());
        }
        if (request.getEmbeddingProvider() != null) {
            current.setEmbeddingProvider(request.getEmbeddingProvider());
            ProviderPreset.Emb preset = ProviderPreset.embedding(request.getEmbeddingProvider());
            current.setEmbeddingApiUrl(request.getEmbeddingApiUrl() != null ? request.getEmbeddingApiUrl() : preset.url());
            current.setEmbeddingModel(request.getEmbeddingModel() != null ? request.getEmbeddingModel() : preset.model());
            current.setEmbeddingDimension(request.getEmbeddingDimension() != null
                    ? request.getEmbeddingDimension() : preset.dimension());
        }
        if (request.getLlmApiKey() != null && !request.getLlmApiKey().isBlank()) {
            current.setLlmApiKeyEncrypted(encrypt(request.getLlmApiKey()));
        }
        if (request.getEmbeddingApiKey() != null && !request.getEmbeddingApiKey().isBlank()) {
            current.setEmbeddingApiKeyEncrypted(encrypt(request.getEmbeddingApiKey()));
        }
        if (request.getRagTopK() != null) current.setRagTopK(request.getRagTopK());
        current.setUpdatedAt(LocalDateTime.now());
        repository.save(current);
        cache = copy(current);
        log.info("[ModelConfig] 配置已更新: llm={}, embedding={}",
                current.getLlmProvider(), current.getEmbeddingProvider());
    }

    /** 构造前端可见 VO：密钥只留末 4 位。 */
    public Map<String, Object> toVo(ModelConfig c) {
        return Map.ofEntries(
                Map.entry("llmProvider", c.getLlmProvider()),
                Map.entry("llmApiUrl", c.getLlmApiUrl() == null ? "" : c.getLlmApiUrl()),
                Map.entry("llmModel", c.getLlmModel() == null ? "" : c.getLlmModel()),
                Map.entry("llmApiKeyMasked", mask(c.getLlmApiKeyEncrypted())),
                Map.entry("llmKeyConfigured", c.getLlmApiKeyEncrypted() != null),
                Map.entry("embeddingProvider", c.getEmbeddingProvider()),
                Map.entry("embeddingApiUrl", c.getEmbeddingApiUrl() == null ? "" : c.getEmbeddingApiUrl()),
                Map.entry("embeddingModel", c.getEmbeddingModel() == null ? "" : c.getEmbeddingModel()),
                Map.entry("embeddingApiKeyMasked", mask(c.getEmbeddingApiKeyEncrypted())),
                Map.entry("embeddingKeyConfigured", c.getEmbeddingApiKeyEncrypted() != null),
                Map.entry("embeddingDimension", c.getEmbeddingDimension()),
                Map.entry("ragTopK", c.getRagTopK()));
    }

    /**
     * 构造问答页可见的脱敏状态：仅暴露演示模式判定所需字段。
     * 不返回 URL/模型名/密钥掩码，避免普通用户获知部署细节。
     */
    public Map<String, Object> toStatusVo(ModelConfig c) {
        boolean keyConfigured = c.getLlmApiKeyEncrypted() != null;
        String provider = c.getLlmProvider() == null ? "" : c.getLlmProvider();
        return Map.of(
                "llmProvider", provider,
                "llmKeyConfigured", keyConfigured,
                "demoMode", !keyConfigured || "mock".equals(provider));
    }

    private String mask(String encrypted) {
        if (encrypted == null) return "";
        String plain = decrypt(encrypted);
        if (plain.length() <= 4) return "****";
        return "sk-****" + plain.substring(plain.length() - 4);
    }

    private ModelConfig copy(ModelConfig src) {
        ModelConfig c = new ModelConfig();
        c.setId(src.getId());
        c.setLlmProvider(src.getLlmProvider());
        c.setLlmApiUrl(src.getLlmApiUrl());
        c.setLlmModel(src.getLlmModel());
        c.setLlmApiKeyEncrypted(src.getLlmApiKeyEncrypted());
        c.setEmbeddingProvider(src.getEmbeddingProvider());
        c.setEmbeddingApiUrl(src.getEmbeddingApiUrl());
        c.setEmbeddingModel(src.getEmbeddingModel());
        c.setEmbeddingApiKeyEncrypted(src.getEmbeddingApiKeyEncrypted());
        c.setEmbeddingDimension(src.getEmbeddingDimension());
        c.setRagTopK(src.getRagTopK());
        return c;
    }

    private byte[] keyBytes() {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return md.digest(masterSecret.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("无法派生加密密钥", e);
        }
    }

    private String encrypt(String plain) {
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes(), "AES"), new GCMParameterSpec(128, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ct, 0, combined, iv.length, ct.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("密钥加密失败", e);
        }
    }

    private String decrypt(String encrypted) {
        if (encrypted == null || encrypted.isBlank()) return "";
        try {
            byte[] combined = Base64.getDecoder().decode(encrypted);
            byte[] iv = new byte[12];
            byte[] ct = new byte[combined.length - 12];
            System.arraycopy(combined, 0, iv, 0, 12);
            System.arraycopy(combined, 12, ct, 0, ct.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes(), "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("[ModelConfig] 密钥解密失败（可能主密钥已变更）: {}", e.getMessage());
            return "";
        }
    }
}
