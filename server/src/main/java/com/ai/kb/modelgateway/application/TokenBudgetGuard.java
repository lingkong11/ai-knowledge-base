package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.infrastructure.TokenBudgetProperties;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.DegradeReason;
import org.slf4j.MDC;

/**
 * 轻量 token 预算守卫：用字符数估算 prompt，并把降级原因写到请求级 meter。
 * 估算偏保守，只用于决定"截断/跳过"，不声称精确 token 数。
 */
public class TokenBudgetGuard {

    private final TokenMeter meter;
    private final TokenBudgetProperties properties;

    public TokenBudgetGuard(TokenMeter meter, TokenBudgetProperties properties) {
        this.meter = meter;
        this.properties = properties;
    }

    public int estimate(LlmRequest request) {
        int chars = (request.system() == null ? 0 : request.system().length())
                + (request.user() == null ? 0 : request.user().length());
        return (int) Math.ceil((double) chars / properties.charsPerToken());
    }

    public int overflowChars(LlmRequest request) {
        return Math.max(0, (estimate(request) - properties.maxPromptTokens()) * properties.charsPerToken());
    }

    public boolean overPromptBudget(LlmRequest request) {
        return estimate(request) > properties.maxPromptTokens();
    }

    public boolean overTotalBudget() {
        return overTotalBudget(MDC.get(BusinessConstants.MDC_TRACE_ID));
    }

    public boolean overTotalBudget(String traceId) {
        return meter.peek(traceId).counts().totalTokens() > properties.maxTotalTokens();
    }

    public void mark(DegradeReason reason) {
        String traceId = MDC.get(BusinessConstants.MDC_TRACE_ID);
        if (traceId != null && !traceId.isBlank()) {
            meter.markDegraded(traceId, reason);
        }
    }

    public String degradedAnswer(DegradeReason reason) {
        return "已降级：" + reason.name() + "。请求超出 token 预算，本次未给出完整模型回答。";
    }
}
