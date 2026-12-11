package com.ai.kb.modelgateway.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 预算阈值在入口处拦截昂贵请求；chars-per-token 故意使用保守估算，
 * 避免引入 provider 专有 tokenizer 造成跨模型耦合，宁可早截断也不超支。
 */
@ConfigurationProperties(prefix = "llm.budget")
public record TokenBudgetProperties(int maxPromptTokens, int maxTotalTokens, int charsPerToken) {

    public TokenBudgetProperties {
        maxPromptTokens = maxPromptTokens <= 0 ? 6000 : maxPromptTokens;
        maxTotalTokens = maxTotalTokens <= 0 ? 12_000 : maxTotalTokens;
        charsPerToken = charsPerToken <= 0 ? 4 : charsPerToken;
    }
}
