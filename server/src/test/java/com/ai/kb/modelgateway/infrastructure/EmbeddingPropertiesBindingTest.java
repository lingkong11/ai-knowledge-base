package com.ai.kb.modelgateway.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * KB-FIX-003 回归：EmbeddingProperties 有两个构造器（5 参主构造 + 4 参兼容），
 * 若未显式标注 @ConstructorBinding，Spring 无法推断绑定入口，应用上下文启动即失败。
 */
class EmbeddingPropertiesBindingTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(EmbeddingProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class);

    @Test
    void bindsAllPropertiesIncludingBatchSize() {
        runner.withPropertyValues(
                "embedding.provider=dashscope",
                "embedding.api.key=sk-test",
                "embedding.model=test-model",
                "embedding.dim=768",
                "embedding.batch-size=7"
        ).run(context -> {
            EmbeddingProperties props = context.getBean(EmbeddingProperties.class);
            assertEquals("dashscope", props.provider());
            assertEquals("sk-test", props.api().key());
            assertEquals("test-model", props.model());
            assertEquals(768, props.dim());
            assertEquals(7, props.batchSize());
        });
    }

    @Test
    void defaultsBatchSizeWhenAbsent() {
        runner.withPropertyValues("embedding.provider=mock").run(context -> {
            EmbeddingProperties props = context.getBean(EmbeddingProperties.class);
            assertEquals(EmbeddingProperties.DEFAULT_BATCH_SIZE, props.batchSize());
        });
    }
}
