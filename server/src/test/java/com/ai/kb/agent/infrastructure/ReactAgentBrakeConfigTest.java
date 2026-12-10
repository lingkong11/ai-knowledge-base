package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.AgentBudget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReactAgentBrakeConfigTest {

    @Test
    void budgetMapsToFrameworkLimits() {
        ReactAgentBrakeConfig config = ReactAgentBrakeConfig.from(new AgentBudget(8, 12000, 3));

        assertEquals(8, config.maxTotalToolCalls());
        assertEquals(3, config.maxCallsPerTool());
        assertEquals(12000, config.tokenBudget());
    }

    @Test
    void maxCallsPerToolIsDerivedFromDuplicateThreshold() {
        ReactAgentBrakeConfig config = ReactAgentBrakeConfig.from(new AgentBudget(5, 1000, 2));
        assertEquals(2, config.maxCallsPerTool());
    }

    @Test
    void rejectsNullBudget() {
        assertThrows(IllegalArgumentException.class, () -> ReactAgentBrakeConfig.from(null));
    }
}
