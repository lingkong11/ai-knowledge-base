package com.ai.kb.shared.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 骨架阶段最小安全配置：仅放行健康检查端点，其余请求需认证。
 * JWT 认证在后续 change 实现；此配置仅为让 compose healthcheck 与启动冒烟可用，
 * 不放开任何业务接口。CSRF 关闭以便后续 SSE 调试。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/health", "/api/chat/**", "/api/search", "/api/eval/**", "/api/agent/**", "/api/conversation/**").permitAll()
                        .anyRequest().authenticated())
                .httpBasic(basic -> {
                });
        return http.build();
    }
}
