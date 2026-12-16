package com.ai.kb.rag.prod;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Day4 下午 · 生产版专用配置。
 *
 * <p>与上午 mock 版（com.ai.kb.config.RagConfig + com.ai.kb.rag.*）完全分离：
 * <ul>
 *   <li>独立包 com.ai.kb.rag.prod，不 import 上午任何类；</li>
 *   <li>独立 Bean 名 prodDocEmbeddingModel / prodQueryEmbeddingModel / prodPgVectorStore；</li>
 *   <li>独立表 day04_vector_store，不碰业务表 document_chunk；</li>
 *   <li>{@code @Profile("prod")}：默认启动仍走上午 mock 版，加 --spring.profiles.active=prod 才加载本套。</li>
 * </ul>
 *
 * <p>真实向量模型用 Spring AI Alibaba 原生 {@link DashScopeEmbeddingModel}，
 * baseUrl 指向 MaaS 专属实例；向量库用 {@link PgVectorStore}，权限过滤下推成 SQL WHERE。
 */
@Configuration
@Profile("prod")
public class ProdPgVectorConfig {

    @Value("${embedding.api-url}")
    private String embUrl;

    @Value("${embedding.api-key}")
    private String embKey;

    @Value("${embedding.model}")
    private String model;

    @Value("${spring.datasource.url}")
    private String dbUrl;

    @Value("${spring.datasource.username}")
    private String dbUser;

    @Value("${spring.datasource.password:}")
    private String dbPwd;

    /**
     * 生产版自建 JdbcTemplate：主工程用的是 spring-boot-starter（非 starter-jdbc），
     * Spring Boot 不会自动装配 JdbcTemplate，这里显式声明，不依赖任何上午 mock 版的 Bean。
     */
    @Bean("prodJdbcTemplate")
    public JdbcTemplate prodJdbcTemplate() {
        return new JdbcTemplate(new DriverManagerDataSource(dbUrl, dbUser, dbPwd));
    }

    /**
     * 从完整兼容端点剥出实例根：
     * https://xxx.maas.aliyuncs.com/compatible-mode/v1 → https://xxx.maas.aliyuncs.com
     * 原生 DashScopeEmbeddingModel 会自己拼原生 embedding 路径。
     */
    private String maasBaseUrl() {
        return embUrl.replaceAll("/compatible-mode/v1/?$", "").replaceAll("/+$", "");
    }

    private DashScopeApi dashScopeApi() {
        return DashScopeApi.builder()
                .baseUrl(maasBaseUrl())
                .apiKey(embKey)
                .build();
    }

    /** 入库用 document 编码：文档向量。 */
    @Bean("prodDocEmbeddingModel")
    public DashScopeEmbeddingModel prodDocEmbeddingModel() {
        return DashScopeEmbeddingModel.builder()
                .dashScopeApi(dashScopeApi())
                .defaultOptions(DashScopeEmbeddingOptions.builder()
                        .model(model)
                        .textType("document")
                        .build())
                .build();
    }

    /** 查询用 query 编码：用 mutate() 复制配置只改 textType，不重复构造 DashScopeApi。 */
    @Bean("prodQueryEmbeddingModel")
    public DashScopeEmbeddingModel prodQueryEmbeddingModel(
            @Qualifier("prodDocEmbeddingModel") DashScopeEmbeddingModel docEmbed) {
        return docEmbed.mutate()
                .defaultOptions(DashScopeEmbeddingOptions.builder()
                        .model(model)
                        .textType("query")
                        .build())
                .build();
    }

    /**
     * pgvector：独立表 day04_vector_store。
     * idType=TEXT 是必须的——默认 UUID，doc-A 这种字符串 id 会报 Invalid UUID string。
     * 作为 @Bean 由 Spring 托管，afterPropertiesSet() 自动建表。
     */
    @Bean("prodPgVectorStore")
    public PgVectorStore prodPgVectorStore(
            @Qualifier("prodJdbcTemplate") JdbcTemplate jdbcTemplate,
            @Qualifier("prodDocEmbeddingModel") DashScopeEmbeddingModel docEmbed) {
        return PgVectorStore.builder(jdbcTemplate, docEmbed)
                .vectorTableName("day04_vector_store")
                .idType(PgVectorStore.PgIdType.TEXT)
                .dimensions(1024)              // 与当前 embedding.model 输出维度一致（实测 1024）
                .initializeSchema(true)
                .build();
    }

    /**
     * 灌库：在所有 Bean 初始化（含建表）完成后运行。
     * 先清空独立表保证可重复启动，再走独立灌库管道灌 3 份带权限标签的文档。
     */
    @Bean("prodSeedRunner")
    public ApplicationRunner prodSeedRunner(
            @Qualifier("prodPgVectorStore") PgVectorStore store,
            @Qualifier("prodJdbcTemplate") JdbcTemplate jdbcTemplate) {
        return args -> {
            jdbcTemplate.execute("DELETE FROM day04_vector_store");
            ProdRagIngestPipeline pipeline = new ProdRagIngestPipeline(store);
            pipeline.ingest("doc-A", """
                    差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 500 元，其他城市 300 元。
                    交通费实报实销，报销需在出差结束后 30 天内提交，发票必须是增值税专用发票。
                    """, "t1", "PUBLIC");
            pipeline.ingest("doc-B", """
                    薪酬保密制度（仅限 HR）。员工薪酬信息属于公司机密，任何员工不得打听或传播他人薪资。
                    违反者视情节给予警告直至解除劳动合同，薪资调整由 HR 统一通知本人。
                    """, "t1", "HR_ONLY");
            pipeline.ingest("doc-C", """
                    差旅报销制度（内部公开）。一线城市出差住宿费每晚上限 800 元，其他城市 400 元。
                    交通费实报实销，报销需在出差结束后 30 天内提交。
                    """, "t2", "PUBLIC");
            System.out.println("[prod] 灌库完成 → 独立表 day04_vector_store（3 份文档，未碰 document_chunk）");
        };
    }
}
