package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.application.CreateKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.FindKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.IngestUseCase;
import com.ai.kb.knowledge.application.ListDocumentsUseCase;
import com.ai.kb.knowledge.application.ListKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.UploadDocumentUseCase;
import com.ai.kb.knowledge.domain.BinaryFileStore;
import com.ai.kb.knowledge.domain.BinaryTextParser;
import com.ai.kb.knowledge.domain.DocumentChunkStore;
import com.ai.kb.knowledge.domain.DocumentStore;
import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class KnowledgeConfig {

    @Bean
    public KnowledgeBaseStore knowledgeBaseStore(JdbcTemplate jdbc) {
        return new JdbcKnowledgeBaseStore(jdbc);
    }

    @Bean
    public CreateKnowledgeBaseUseCase createKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        return new CreateKnowledgeBaseUseCase(store);
    }

    @Bean
    public ListKnowledgeBaseUseCase listKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        return new ListKnowledgeBaseUseCase(store);
    }

    @Bean
    public FindKnowledgeBaseUseCase findKnowledgeBaseUseCase(KnowledgeBaseStore store) {
        return new FindKnowledgeBaseUseCase(store);
    }

    @Bean
    public DocumentChunkStore documentChunkStore(JdbcTemplate jdbc) {
        return new PgVectorChunkStore(jdbc);
    }

    @Bean
    public DocumentStore documentStore(JdbcTemplate jdbc) {
        return new JdbcDocumentStore(jdbc);
    }

    @Bean
    public BinaryTextParser binaryTextParser() {
        return new TikaTextParser();
    }

    @Bean
    public BinaryFileStore binaryFileStore(@Value("${knowledge.upload-dir:./uploads}") String uploadDir) {
        return new LocalFileStore(uploadDir);
    }

    @Bean
    public IngestUseCase ingestUseCase(EmbedPort embedPort, DocumentChunkStore chunkStore) {
        return new IngestUseCase(new TikaTextParser(), new com.ai.kb.knowledge.domain.ChunkingPolicy(),
                embedPort, chunkStore, 800, 80);
    }

    @Bean
    public UploadDocumentUseCase uploadDocumentUseCase(FindKnowledgeBaseUseCase findKb,
                                                       DocumentStore documentStore,
                                                       BinaryFileStore fileStore,
                                                       BinaryTextParser parser,
                                                       IngestUseCase ingestUseCase) {
        return new UploadDocumentUseCase(findKb, documentStore, fileStore, parser, ingestUseCase);
    }

    @Bean
    public ListDocumentsUseCase listDocumentsUseCase(DocumentStore documentStore) {
        return new ListDocumentsUseCase(documentStore);
    }
}
