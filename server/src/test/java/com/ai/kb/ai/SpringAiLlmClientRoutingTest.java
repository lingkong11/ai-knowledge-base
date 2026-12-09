package com.ai.kb.ai;

import com.ai.kb.entity.ModelConfig;
import com.ai.kb.service.ModelConfigService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** 供应商路由：DeepSeek 走 OpenAI 兼容端点，URL/Key/Model 取自 ModelConfigService。 */
class SpringAiLlmClientRoutingTest {

    private HttpServer server;
    private final AtomicReference<String> capturedBody = new AtomicReference<>();
    private final AtomicReference<String> capturedAuth = new AtomicReference<>();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            InputStream in = exchange.getRequestBody();
            capturedBody.set(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String resp = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"mock-reply\"}}]}";
            byte[] out = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void deepSeekUsesConfiguredUrlKeyAndModel() {
        ModelConfig cfg = new ModelConfig();
        cfg.setLlmProvider("deepseek");
        cfg.setLlmModel("deepseek-chat");
        cfg.setLlmApiUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions");

        ModelConfigService configService = Mockito.mock(ModelConfigService.class);
        Mockito.when(configService.current()).thenReturn(cfg);
        Mockito.when(configService.llmKey()).thenReturn("sk-unit-test");

        SpringAiLlmClient client = new SpringAiLlmClient(configService);
        String answer = client.chat("测试问题");

        assertEquals("mock-reply", answer);
        assertEquals("Bearer sk-unit-test", capturedAuth.get());
        assertTrue(capturedBody.get().contains("deepseek-chat"));
        assertTrue(capturedBody.get().contains("测试问题"));
        assertTrue(capturedBody.get().contains("\"stream\":false"));
    }
}
