package com.ai.kb.stream;

import reactor.core.publisher.Flux;
import java.time.Duration;
import java.util.List;

public class MockStreamClient implements StreamLlmClient {

    private static final String ANSWER = "你好我是通义千问很高兴为你服务";
    private int callCount = 0;

    @Override
    public Flux<String> stream(String userMessage) {
        // 用 defer 让"第几次调用"在每次订阅(含重试)时才计算，才能观察到重试计数
        return Flux.defer(() -> {
            callCount++;
            System.out.println("[mock] 第 " + callCount + " 次订阅流");

            // 前 2 次故意失败，第 3 次成功 —— 用来观察指数退避重试
            if (callCount <= 2) {
                return Flux.error(new IllegalStateException("模拟服务端瞬时故障 #" + callCount));
            }

            List<String> tokens = ANSWER.chars()
                    .mapToObj(c -> String.valueOf((char) c))
                    .toList();
            return Flux.fromIterable(tokens).delayElements(Duration.ofMillis(200));
        });
    }

    @Override
    public String provider() {
        return "mock-stream";
    }
}
