package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.application.CreateKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.FindKnowledgeBaseUseCase;
import com.ai.kb.knowledge.application.ListKnowledgeBaseUseCase;
import com.ai.kb.knowledge.domain.KnowledgeBaseStore;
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
}
