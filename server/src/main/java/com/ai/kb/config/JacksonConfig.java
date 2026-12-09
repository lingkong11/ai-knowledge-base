package com.ai.kb.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Jackson 2 ObjectMapper 配置
//
// 背景：Spring Boot 4 已将默认 JSON 栈迁移到 Jackson 3，其 JacksonAutoConfiguration
// 只注册 Jackson 3 类型的 ObjectMapper Bean。而本项目仍基于 Jackson 2：
// 显式依赖 jackson-databind 2.x、DTO 使用 @JsonInclude（Jackson 2 注解），
// 且 RAGController 等以构造器方式注入 Jackson 2 的 ObjectMapper。
//
// 因此显式补一个 Jackson 2 的 ObjectMapper Bean，消除启动时的 Bean 缺失错误。
// Bean 名与 Boot 4 自动配置的 Jackson 3 ObjectMapper 区分开，
// 两者类型不同，按类型注入互不干扰。
@Configuration
public class JacksonConfig {

    @Bean("jackson2ObjectMapper")
    public ObjectMapper jackson2ObjectMapper() {
        return new ObjectMapper();
    }
}
