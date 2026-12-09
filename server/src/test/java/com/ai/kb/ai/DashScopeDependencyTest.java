package com.ai.kb.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// 锁定 Spring AI Alibaba 依赖形态：项目只用 DashScopeChatModel 的原生 API
// （由 SpringAiLlmClient 手动 builder 构建，密钥来自运行时 ModelConfig），
// 不需要 starter 的自动配置。
//
// starter 带入的 DashScopeAudioSpeechAutoConfiguration 等 11 个自动配置类，
// 在无 api-key 时会强制创建 Bean 并导致启动失败，否则应用起不来。
// 本测试确保这些自动配置类不在 classpath 上。
class DashScopeDependencyTest {

    @Test
    void dashScopeAutoConfigurationMustNotBeOnClasspath() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("com.alibaba.cloud.ai.autoconfigure.dashscope.DashScopeAudioSpeechAutoConfiguration"),
                "不应引入 DashScope 自动配置：无 api-key 时会导致启动失败");
    }

    @Test
    void dashScopeChatModelMustBeAvailable() {
        assertDoesNotThrow(() -> Class.forName("com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel"),
                "手动构建所需的 DashScopeChatModel 必须在 classpath 上");
    }
}
