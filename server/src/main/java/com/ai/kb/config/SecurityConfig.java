package com.ai.kb.config;

import com.ai.kb.security.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 配置
 * 
 * 安全策略：
 * - JWT 无状态认证（不使用 Session）
 * - 所有 API 默认需要认证，以下路径除外：
 *   - POST /api/auth/register（注册）
 *   - POST /api/auth/login（登录）
 *   - GET /health（健康检查）
 * - 密码 BCrypt 加密存储
 * - 连续认证失败暂不锁定（v2.0 增强）
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // 启用 @PreAuthorize 注解
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    /**
     * 安全过滤器链
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 禁用 CSRF（JWT 无状态，不需要）
                .csrf(AbstractHttpConfigurer::disable)

                // 无状态 Session（JWT 天然无状态）
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 请求授权规则
                .authorizeHttpRequests(auth -> auth
                        // 公开路径：认证相关
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/refresh").permitAll()

                        // 公开路径：健康检查
                        .requestMatchers("/api/health").permitAll()
                        .requestMatchers("/error").permitAll()

                        // 管理后台接口：仅 ADMIN 可访问
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")

                        // 其他所有请求：需登录
                        .anyRequest().authenticated()
                )

                // 将 JWT 过滤器插入 UsernamePasswordAuthenticationFilter 之前
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * 密码编码器（BCrypt）
     * BCrypt 单向哈希，相同输入每次哈希结果不同（加盐），
     * 验证时通过 BCrypt.checkpw(raw, encoded) 比较
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        // strength=10：加密强度，越高越慢越安全（生产建议 12-14）
        return new BCryptPasswordEncoder(10);
    }

    /**
     * AuthenticationManager（用于认证逻辑）
     */
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
