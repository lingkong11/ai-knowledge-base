package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.shared.domain.DegradeReason;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DoneDtoContractTest {

    @Test
    void legacyTwoArgConstructorDefaultsToNotDegraded() {
        ChatDtos.DoneDto dto = new ChatDtos.DoneDto("mock", 12);

        assertFalse(dto.degraded());
        assertNull(dto.reason());
        assertEquals(12, dto.totalTokens());
    }

    @Test
    void degradeFieldsAreCarried() {
        ChatDtos.DoneDto dto = new ChatDtos.DoneDto("mock", 0, true, DegradeReason.TOKEN_BUDGET.name());

        assertTrue(dto.degraded());
        assertEquals("TOKEN_BUDGET", dto.reason());
    }
}
