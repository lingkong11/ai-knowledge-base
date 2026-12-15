package com.ai.kb.stream;

import reactor.core.publisher.Flux;

/**
 * 流式遥控器：问一句，拿到一段"逐 token 推送"的回答流。
 */
public interface StreamLlmClient {

    /** 流式提问：返回的 Flux 每发射一个元素就是一个 token/片段 */
    Flux<String> stream(String userMessage);

    /** 当前供应商，方便日志观察 */
    String provider();
}