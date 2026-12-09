package com.ai.kb;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

// 应用上下文启动冒烟测试，覆盖两次真实启动失败的根因。
// 因为单元测试不会触发自动配置，必须真正加载 ApplicationContext 才能捕获。
// 用 H2 替代 PostgreSQL、关闭 MinIO 自动建桶，使上下文可在无外部依赖下加载。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:kb_startup;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "minio.auto-create-bucket=false",
        "webhook.enabled=false"
})
class ApplicationContextStartupTest {

    @Test
    void contextLoadsWithoutExternalServices() {
        // 上下文成功加载即证明启动链路无 Bean 创建失败
    }
}
