package com.ai.kb.modelgateway.domain;

/**
 * 流式输出接收器。domain 不依赖 Reactor，外部框架只在适配器里适配此接口。
 */
public interface LlmStreamSink {

    void accept(LlmChunk chunk);
}
