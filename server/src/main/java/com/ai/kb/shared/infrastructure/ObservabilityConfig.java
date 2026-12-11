package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.application.CallLogger;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.CallLogStore;
import com.ai.kb.shared.domain.TokenUsageStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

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

    @Bean
    public TokenUsageStore tokenUsageStore(JdbcTemplate jdbc) {
        return new JdbcTokenUsageStore(jdbc);
    }

    @Bean
    public TokenMeter tokenMeter() {
        return new TokenMeter();
    }

    @Bean
    public TokenMeterInterceptor tokenMeterInterceptor(TokenMeter meter, TokenUsageStore store) {
        return new TokenMeterInterceptor(meter, store);
    }

    @Bean
    public WebMvcConfigurer tokenUsageWebMvcConfigurer(TokenMeterInterceptor interceptor) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor);
            }
        };
    }

}
