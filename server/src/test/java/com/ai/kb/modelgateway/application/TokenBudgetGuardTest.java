package com.ai.kb.modelgateway.application;

import com.ai.kb.modelgateway.domain.LlmRequest;
import com.ai.kb.modelgateway.infrastructure.TokenBudgetProperties;
import com.ai.kb.shared.application.TokenMeter;
import com.ai.kb.shared.domain.BusinessConstants;
import com.ai.kb.shared.domain.DegradeReason;
import com.ai.kb.shared.domain.TokenCounts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.*;

class TokenBudgetGuardTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void estimatesTokensFromChars() {
        TokenBudgetGuard guard = new TokenBudgetGuard(new TokenMeter(),
                new TokenBudgetProperties(10, 20, 4));

        assertEquals(3, guard.estimate(new LlmRequest("1234", "12345678")));
    }

    @Test
    void totalBudgetDetectsAccumulatedUsage() {
        TokenMeter meter = new TokenMeter();
        meter.register("trace-1", "t1", "admin");
        meter.add("trace-1", TokenCounts.of(8, 8));
        TokenBudgetGuard guard = new TokenBudgetGuard(meter, new TokenBudgetProperties(10, 15, 4));

        assertTrue(guard.overTotalBudget("trace-1"));
        assertFalse(guard.overTotalBudget("trace-2"));
    }

    @Test
    void markRecordsDegradeReasonOnCurrentTrace() {
        TokenMeter meter = new TokenMeter();
        meter.register("trace-1", "t1", "admin");
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-1");
        TokenBudgetGuard guard = new TokenBudgetGuard(meter, new TokenBudgetProperties(10, 20, 4));

        guard.mark(DegradeReason.TOKEN_BUDGET);

        assertEquals(DegradeReason.TOKEN_BUDGET, meter.drain("trace-1").reason());
        assertTrue(guard.degradedAnswer(DegradeReason.TOKEN_BUDGET).contains("TOKEN_BUDGET"));
    }
}
