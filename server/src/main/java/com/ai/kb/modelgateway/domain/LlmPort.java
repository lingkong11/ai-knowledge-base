package com.ai.kb.modelgateway.domain;

/**
 * 模型网关端口。业务层只依赖此接口，provider 切换不影响调用方。
 */
public interface LlmPort {

    LlmResponse call(LlmRequest request);

    void stream(LlmRequest request, LlmStreamSink sink);
}
