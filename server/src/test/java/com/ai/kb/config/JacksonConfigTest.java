package com.ai.kb.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// 锁定 Spring Boot 4 下 Jackson 2 的 ObjectMapper Bean 可用。
//
// 背景：Boot 4 的 JacksonAutoConfiguration 只注册 Jackson 3（tools.jackson）类型，
// 而 RAGController 必须按构造器注入 Jackson 2（com.fasterxml.jackson），
// 否则类型不匹配、缺 Bean 会让应用启动失败。
class JacksonConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(JacksonConfig.class);

    @Test
    void providesJackson2ObjectMapperBean() {
        runner.run(ctx -> {
            assertNull(ctx.getStartupFailure(), "上下文不应有启动失败");
            ObjectMapper om = ctx.getBean(ObjectMapper.class);
            assertNotNull(om, "Jackson 2 ObjectMapper Bean 应当存在");
            String json = assertDoesNotThrow(() -> om.writeValueAsString(Map.of("k", "v")));
            assertEquals("{\"k\":\"v\"}", json);
        });
    }

    @Test
    void coexistsWithBoot4JacksonAutoConfiguration() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withUserConfiguration(JacksonConfig.class)
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure(), "与 Boot 4 自动配置共存不应启动失败");
                    assertNotNull(ctx.getBean(com.fasterxml.jackson.databind.ObjectMapper.class),
                            "Jackson 2 ObjectMapper 应可用");
                });
    }
}
