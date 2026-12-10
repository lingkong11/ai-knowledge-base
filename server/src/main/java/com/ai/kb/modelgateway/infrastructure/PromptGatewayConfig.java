package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.application.PromptSpecResolver;
import com.ai.kb.modelgateway.domain.PromptSpecStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class PromptGatewayConfig {

    @Bean
    public PromptSpecStore promptSpecStore(JdbcTemplate jdbc) {
        return new JdbcPromptSpecStore(jdbc);
    }

    @Bean
    public PromptSpecResolver promptSpecResolver(PromptSpecStore store) {
        return new PromptSpecResolver(store);
    }
}
