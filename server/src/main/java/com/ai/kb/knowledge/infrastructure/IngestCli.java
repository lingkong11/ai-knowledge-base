package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.application.IngestUseCase;
import com.ai.kb.knowledge.domain.ChunkingPolicy;
import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.knowledge.domain.IngestResult;
import com.ai.kb.knowledge.domain.ParsedDocument;
import com.ai.kb.modelgateway.infrastructure.EmbeddingPortFactory;
import com.ai.kb.modelgateway.infrastructure.EmbeddingProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 离线入库入口：java -cp ... IngestCli <文件> <docId> <kbId> <tenantId> [chunkSize] [overlap]。
 * 不依赖 Web 容器，用环境变量读 PG 与 Embedding 配置。
 */
public final class IngestCli {

    private IngestCli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("用法: IngestCli <文件> <docId> <kbId> <tenantId> [chunkSize] [overlap]");
            System.exit(2);
        }
        Path file = Path.of(args[0]);
        String docId = args[1];
        String kbId = args[2];
        String tenantId = args[3];
        int chunkSize = args.length > 4 ? Integer.parseInt(args[4]) : 800;
        int overlap = args.length > 5 ? Integer.parseInt(args[5]) : 80;

        EmbeddingProperties embedProps = new EmbeddingProperties(
                env("EMBEDDING_PROVIDER", "mock"),
                new EmbeddingProperties.Api(env("EMBEDDING_API_URL", ""), env("EMBEDDING_API_KEY", "")),
                env("EMBEDDING_MODEL", "qwen3.7-text-embedding-flash"),
                Integer.parseInt(env("EMBEDDING_DIM", "1024")));
        EmbedPort embedPort = EmbeddingPortFactory.create(embedProps);

        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setUrl(env("SPRING_DATASOURCE_URL", "jdbc:postgresql://localhost:5432/knowledge_base?stringtype=unspecified"));
        dataSource.setUsername(env("POSTGRES_USER", "postgres"));
        dataSource.setPassword(env("POSTGRES_PASSWORD", ""));
        dataSource.setDriverClassName("org.postgresql.Driver");

        registerDocument(new JdbcTemplate(dataSource), docId, kbId, tenantId, file.getFileName().toString());
        IngestUseCase useCase = new IngestUseCase(new TikaTextParser(), new ChunkingPolicy(), embedPort,
                new PgVectorChunkStore(new JdbcTemplate(dataSource)), chunkSize, overlap);
        ParsedDocument document = new ParsedDocument(docId, kbId, tenantId,
                file.getFileName().toString(), Files.readString(file));
        IngestResult result = useCase.ingest(document);
        System.out.println("docId=" + result.docId() + " status=" + result.status() + " chunks=" + result.chunkCount());
    }

    private static void registerDocument(JdbcTemplate jdbc, String docId, String kbId, String tenantId, String fileName) {
        String sql = "INSERT INTO document (id, tenant_id, kb_id, file_name) VALUES (?, ?, ?, ?) "
                + "ON CONFLICT (id) DO UPDATE SET file_name = EXCLUDED.file_name";
        jdbc.update(sql, docId, tenantId, kbId, fileName);
    }

    private static String env(String key, String fallback) {
        String value = System.getenv(key);
        return value == null || value.isBlank() ? fallback : value;
    }
}
