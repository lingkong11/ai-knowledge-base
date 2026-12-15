
package com.ai.kb.stream;

import com.ai.kb.chat.LlmClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.util.retry.Retry;

import java.time.Duration;

@RestController
@RequestMapping("/stream")
public class StreamChatController {

    @Autowired
    private StreamLlmClient llmClient;

    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestParam String question) {
        System.out.println("收到流式问题：" + question + "，供应商：" + llmClient.provider());

        Retry retry = Retry.backoff(4, Duration.ofMillis(200))
                .maxBackoff(Duration.ofSeconds(2))
                .jitter(0.5)
                .filter(t -> t instanceof IllegalStateException)
                .doBeforeRetry(sig -> System.out.println(
                        "[retry] 第 " + sig.totalRetries() + " 次重试，原因：" + sig.failure().getMessage()));

        return llmClient.stream(question)
                .timeout(Duration.ofSeconds(30))
                .retryWhen(retry);
    }

}
