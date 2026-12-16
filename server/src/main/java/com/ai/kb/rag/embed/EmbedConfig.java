package com.ai.kb.rag.embed;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingModel;
import com.alibaba.cloud.ai.dashscope.embedding.text.DashScopeEmbeddingOptions;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 真实向量模型 + pgvector 的唯一装配中心（独立模块，默认启动即加载）。
 *
 * <p>与工程内其它三套向量代码完全隔离：
 * <ul>
 *   <li>com.ai.kb.config.RagConfig：mock 版 SimpleVectorStore（默认加载）；</li>
 *   <li>com.ai.kb.rag.prod.ProdPgVectorConfig：Day4 教学版（仅 prod profile）；</li>
 *   <li>com.ai.kb.rag.hybrid：Day5 混合检索（默认加载，仅用 VectorStore 接口且带 qualifier）。</li>
 * </ul>
 * 本模块所有 Bean 名统一 embed 前缀，全部注入点用 {@code @Qualifier} 精确匹配，
 * 因此即使多套共存也不会出现按类型注入歧义。
 *
 * <p>原生 API 链路（不用自写 HTTP 客户端）：
 * {@code DashScopeApi.builder().baseUrl(实例根).apiKey(key)} →
 * {@code DashScopeEmbeddingModel.builder().dashScopeApi(api).defaultOptions(options)} →
 * {@code PgVectorStore.builder(jdbc, docEmbed)}。
 */
@Configuration
@EnableConfigurationProperties(EmbeddingProperties.class)
public class EmbedConfig {

    @Value("${spring.datasource.url}")
    private String dbUrl;

    @Value("${spring.datasource.username}")
    private String dbUser;

    @Value("${spring.datasource.password:}")
    private String dbPwd;

    /**
     * 自建 JdbcTemplate：主工程用 spring-boot-starter 而非 starter-jdbc，
     * Spring Boot 不会自动装配 JdbcTemplate，这里显式声明，独立命名。
     */
    @Bean("embedJdbcTemplate")
    public JdbcTemplate embedJdbcTemplate() {
        return new JdbcTemplate(new DriverManagerDataSource(dbUrl, dbUser, dbPwd));
    }

    /**
     * 从完整兼容端点剥出实例根：
     * https://xxx.maas.aliyuncs.com/compatible-mode/v1 → https://xxx.maas.aliyuncs.com
     * 原生 DashScopeEmbeddingModel 会自己拼原生 embedding 路径，所以这里只给实例根。
     */
    private String baseUrl(EmbeddingProperties p) {
        String url = p.getApiUrl();
        if (url == null || url.isBlank()) {
            throw new IllegalStateException(
                    "rag.embed.api-url 未配置；请在环境变量设置 EMBEDDING_API_URL（MaaS 实例端点）");
        }
        return url.replaceAll("/compatible-mode/v1/?$", "").replaceAll("/+$", "");
    }

    /** 原生 DashScopeApi：框架负责签名、路径、序列化，我们不自己拼 HTTP。 */
    private DashScopeApi dashScopeApi(EmbeddingProperties p) {
        return DashScopeApi.builder()
                .baseUrl(baseUrl(p))
                .apiKey(p.getApiKey())
                .build();
    }

    /** 文档侧 embedding options：textType=document（配置化）。 */
    private DashScopeEmbeddingOptions docOptions(EmbeddingProperties p) {
        DashScopeEmbeddingOptions.Builder b = DashScopeEmbeddingOptions.builder()
                .model(p.getModel())
                .textType(p.getDocTextType());
        if (p.isSendDimensions()) {
            b.dimensions(p.getDimensions());
        }
        return b.build();
    }

    /** 查询侧 embedding options：textType=query（配置化），与文档侧配对。 */
    private DashScopeEmbeddingOptions queryOptions(EmbeddingProperties p) {
        DashScopeEmbeddingOptions.Builder b = DashScopeEmbeddingOptions.builder()
                .model(p.getModel())
                .textType(p.getQueryTextType());
        if (p.isSendDimensions()) {
            b.dimensions(p.getDimensions());
        }
        return b.build();
    }

    /** 入库向量模型：文档用 document 编码。 */
    @Bean("embedDocEmbeddingModel")
    public DashScopeEmbeddingModel embedDocEmbeddingModel(EmbeddingProperties p) {
        return DashScopeEmbeddingModel.builder()
                .dashScopeApi(dashScopeApi(p))
                .defaultOptions(docOptions(p))
                .build();
    }

    /**
     * 查询向量模型：用 mutate() 复制 doc 实例只改 textType，复用同一个 DashScopeApi，
     * 避免重复构造客户端（mutate 是框架原生提供的复制能力）。
     */
    @Bean("embedQueryEmbeddingModel")
    public DashScopeEmbeddingModel embedQueryEmbeddingModel(
            EmbeddingProperties p,
            @Qualifier("embedDocEmbeddingModel") DashScopeEmbeddingModel docEmbed) {
        return docEmbed.mutate()
                .defaultOptions(queryOptions(p))
                .build();
    }

    /**
     * pgvector 向量库：表名 / 主键类型 / 维度 / 是否建表全部配置化。
     * idType=TEXT 是必须的——默认 UUID，字符串 id（如 doc-A）会报 Invalid UUID string。
     * 作为 @Bean 由 Spring 托管，afterPropertiesSet() 会在启动时自动建表。
     */
    @Bean("embedVectorStore")
    public PgVectorStore embedVectorStore(
            @Qualifier("embedJdbcTemplate") JdbcTemplate jdbc,
            @Qualifier("embedDocEmbeddingModel") DashScopeEmbeddingModel docEmbed,
            EmbeddingProperties p) {
        return PgVectorStore.builder(jdbc, docEmbed)
                .vectorTableName(p.getVectorTable())
                .idType(PgVectorStore.PgIdType.valueOf(p.getIdType().toUpperCase()))
                .dimensions(p.getDimensions())
                .initializeSchema(p.isInitializeSchema())
                .build();
    }

    /**
     * 灌库 Runner：先清空独立表保证可重复启动，再按配置的 seed-docs 灌入。
     *
     * <p>健壮性：整段包在 try-catch 里——若 Key 无效 / 端点不通 / 维度不匹配导致灌库失败，
     * 只打 WARN 日志不让应用启动失败。这样"应用能起来、检索端点才报错"，便于排查。
     */
    @Bean("embedSeedRunner")
    public ApplicationRunner embedSeedRunner(
            @Qualifier("embedVectorStore") PgVectorStore store,
            @Qualifier("embedJdbcTemplate") JdbcTemplate jdbc,
            EmbeddingProperties p) {
        return args -> {
            if (!p.isSeedOnStart()) {
                System.out.println("[embed] seed-on-start=false，跳过灌库");
                return;
            }
            try {
                jdbc.execute("DELETE FROM " + p.getVectorTable());
                EmbeddingIngestPipeline pipeline = new EmbeddingIngestPipeline(store, p);
                int total = 0;
                for (EmbeddingProperties.SeedDoc d : p.getSeedDocs()) {
                    total += pipeline.ingest(d.getId(), d.getText(), d.getTenantId(), d.getDocType());
                }
                System.out.printf("[embed] 灌库完成 → 表 %s（%d 份文档 / %d 个切块，未碰 document_chunk）%n",
                        p.getVectorTable(), p.getSeedDocs().size(), total);
            } catch (Exception e) {
                System.err.println("[embed] 灌库失败（不影响启动，请检查 Key/端点/维度）：" + e.getMessage());
            }
        };
    }
}
