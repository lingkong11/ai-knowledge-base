package com.ai.kb.rag.embed;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 真实向量模型 + pgvector 的全部可调参数，统一在 application.yml 的 {@code rag.embed} 前缀下配置。
 *
 * <p>设计目标：Java 代码里零硬编码。端点、Key、模型、维度、textType、表名、idType、切块参数、
 * 检索参数、种子文档全部走配置。改模型/换端点/调切块，只改 yml（或对应环境变量），不动代码。
 *
 * <p>Spring Boot 会自动做松散绑定：yml 的 {@code api-url} → 字段 {@code apiUrl}，
 * {@code seed-docs[0].tenant-id} → {@code SeedDoc.tenantId}。
 */
@ConfigurationProperties(prefix = "rag.embed")
public class EmbeddingProperties {

    /** MaaS 兼容端点，可带 /compatible-mode/v1 后缀（配置类会自动剥掉取实例根）。 */
    private String apiUrl;

    /** API Key，务必通过环境变量注入，不写死在 yml。 */
    private String apiKey;

    /** 向量模型名，输出维度须与 {@link #dimensions} 一致。 */
    private String model = "text-embedding-v3";

    /** 向量维度，用于 pgvector 建表（vector(N)），须等于模型实际输出维度。 */
    private int dimensions = 1024;

    /**
     * 是否在 embedding 请求里显式传 dimensions 参数。
     * MaaS 托管模型默认输出即目标维度时保持 false 最稳；只有模型需要提供 dimensions 才打开。
     */
    private boolean sendDimensions = false;

    /** 文档入库时的 textType（DashScope 区分 document / query 两种编码空间）。 */
    private String docTextType = "document";

    /** 查询检索时的 textType，必须与入库侧配对，否则向量不在同一空间。 */
    private String queryTextType = "query";

    /** 独立向量表名，与业务表 document_chunk、教学表 day04_vector_store 都不冲突。 */
    private String vectorTable = "rag_embed_vector";

    /** 主键类型：TEXT / UUID / INTEGER / BIGINT；字符串 id 必须用 TEXT。 */
    private String idType = "TEXT";

    /** 启动时是否自动建表（PgVectorStore.initializeSchema）。 */
    private boolean initializeSchema = true;

    /** 切块大小（token 数）。 */
    private int chunkSize = 100;

    /** 切块重叠（token 数），缓解跨块语义断裂。 */
    private int chunkOverlap = 20;

    /** 最小切块字符数，过短的尾块会被并入前一块。 */
    private int minChunkSizeChars = 20;

    /** 检索默认返回条数。 */
    private int topK = 5;

    /** 相似度阈值，0.0 表示不过滤。 */
    private double similarityThreshold = 0.0;

    /** 启动时是否灌入种子文档。 */
    private boolean seedOnStart = true;

    /** 种子文档列表（id / 正文 / 租户 / 文档类型），全部由 yml 提供。 */
    private List<SeedDoc> seedDocs = new ArrayList<>();

    public static class SeedDoc {
        private String id;
        private String text;
        private String tenantId;
        private String docType;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public String getTenantId() {
            return tenantId;
        }

        public void setTenantId(String tenantId) {
            this.tenantId = tenantId;
        }

        public String getDocType() {
            return docType;
        }

        public void setDocType(String docType) {
            this.docType = docType;
        }
    }

    public String getApiUrl() {
        return apiUrl;
    }

    public void setApiUrl(String apiUrl) {
        this.apiUrl = apiUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public void setDimensions(int dimensions) {
        this.dimensions = dimensions;
    }

    public boolean isSendDimensions() {
        return sendDimensions;
    }

    public void setSendDimensions(boolean sendDimensions) {
        this.sendDimensions = sendDimensions;
    }

    public String getDocTextType() {
        return docTextType;
    }

    public void setDocTextType(String docTextType) {
        this.docTextType = docTextType;
    }

    public String getQueryTextType() {
        return queryTextType;
    }

    public void setQueryTextType(String queryTextType) {
        this.queryTextType = queryTextType;
    }

    public String getVectorTable() {
        return vectorTable;
    }

    public void setVectorTable(String vectorTable) {
        this.vectorTable = vectorTable;
    }

    public String getIdType() {
        return idType;
    }

    public void setIdType(String idType) {
        this.idType = idType;
    }

    public boolean isInitializeSchema() {
        return initializeSchema;
    }

    public void setInitializeSchema(boolean initializeSchema) {
        this.initializeSchema = initializeSchema;
    }

    public int getChunkSize() {
        return chunkSize;
    }

    public void setChunkSize(int chunkSize) {
        this.chunkSize = chunkSize;
    }

    public int getChunkOverlap() {
        return chunkOverlap;
    }

    public void setChunkOverlap(int chunkOverlap) {
        this.chunkOverlap = chunkOverlap;
    }

    public int getMinChunkSizeChars() {
        return minChunkSizeChars;
    }

    public void setMinChunkSizeChars(int minChunkSizeChars) {
        this.minChunkSizeChars = minChunkSizeChars;
    }

    public int getTopK() {
        return topK;
    }

    public void setTopK(int topK) {
        this.topK = topK;
    }

    public double getSimilarityThreshold() {
        return similarityThreshold;
    }

    public void setSimilarityThreshold(double similarityThreshold) {
        this.similarityThreshold = similarityThreshold;
    }

    public boolean isSeedOnStart() {
        return seedOnStart;
    }

    public void setSeedOnStart(boolean seedOnStart) {
        this.seedOnStart = seedOnStart;
    }

    public List<SeedDoc> getSeedDocs() {
        return seedDocs;
    }

    public void setSeedDocs(List<SeedDoc> seedDocs) {
        this.seedDocs = seedDocs;
    }
}
