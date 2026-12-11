package com.ai.kb.modelgateway.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * llm.resilience.* 配置。默认宽松，避免本地开发与 mock 环境误伤。
 */
@ConfigurationProperties(prefix = "llm.resilience")
public record ResilienceProperties(int maxConcurrent, float failureRateThreshold, int minimumCalls,
                                   int openDurationMs, int slidingWindowSize, int permittedHalfOpenCalls) {

    public ResilienceProperties {
        maxConcurrent = maxConcurrent <= 0 ? 4 : maxConcurrent;
        failureRateThreshold = failureRateThreshold <= 0 ? 50f : failureRateThreshold;
        minimumCalls = minimumCalls <= 0 ? 5 : minimumCalls;
        openDurationMs = openDurationMs <= 0 ? 30_000 : openDurationMs;
        slidingWindowSize = slidingWindowSize <= 0 ? 20 : slidingWindowSize;
        permittedHalfOpenCalls = permittedHalfOpenCalls <= 0 ? 2 : permittedHalfOpenCalls;
    }
}
