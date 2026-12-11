package com.ai.kb.shared.infrastructure;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 给应用线程池挂 MDC 装饰器，让 SSE 异步任务继承 traceId。
 * 独立配置类 + 静态 Bean 方法，避免 BeanPostProcessor 提前实例化其它配置。
 */
@Configuration(proxyBeanMethods = false)
public class MdcTaskDecoratorConfig {

    @Bean
    public static BeanPostProcessor mdcTaskDecoratorPostProcessor() {
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof ThreadPoolTaskExecutor executor) {
                    executor.setTaskDecorator(decorator);
                }
                return bean;
            }
        };
    }
}
