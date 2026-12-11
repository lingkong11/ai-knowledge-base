package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.domain.CallLogStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 可观测性装配：JDBC 日志存储 + 日志门面。
 */
@Configuration
public class ObservabilityConfig {

    @Bean
    public CallLogStore callLogStore(JdbcTemplate jdbc) {
        return new JdbcCallLogStore(jdbc);
    }

    @Bean
    public CallLogger callLogger(CallLogStore store) {
        return new CallLogger(store);
    }

    @Bean
    public ApiLogAspect apiLogAspect(CallLogger callLogger) {
        return new ApiLogAspect(callLogger);
    }
}
