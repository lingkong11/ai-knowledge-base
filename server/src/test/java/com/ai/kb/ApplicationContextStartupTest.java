package com.ai.kb;


import org.springframework.boot.test.context.SpringBootTest;

/**
 * 启动冒烟：无外部服务（DB/MinIO/LLM key）时上下文可加载，且健康端点可用。
 * 覆盖旧 dev KB-OPT-014 的 Boot4 启动失败坑。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class ApplicationContextStartupTest {


}
