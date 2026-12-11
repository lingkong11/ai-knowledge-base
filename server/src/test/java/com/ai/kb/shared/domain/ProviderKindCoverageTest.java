package com.ai.kb.shared.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProviderKindCoverageTest {

    @Test
    void fromConfigMapsAllValuesAndDefaults() {
        assertEquals(ProviderKind.MOCK, ProviderKind.fromConfig(null));
        assertEquals(ProviderKind.MOCK, ProviderKind.fromConfig("  "));
        assertEquals(ProviderKind.DASHSCOPE, ProviderKind.fromConfig("DASHSCOPE"));
        assertEquals(ProviderKind.DEEPSEEK, ProviderKind.fromConfig("deepseek"));
        assertEquals("openai", ProviderKind.OPENAI.configValue());
        assertThrows(IllegalArgumentException.class, () -> ProviderKind.fromConfig("gemini"));
    }

    @Test
    void fromConfigOrNullReturnsNullForUnknown() {
        assertEquals(ProviderKind.MOCK, ProviderKind.fromConfigOrNull(null));
        assertEquals(ProviderKind.MOCK, ProviderKind.fromConfigOrNull(""));
        assertEquals(ProviderKind.DASHSCOPE, ProviderKind.fromConfigOrNull("DashScope"));
        assertNull(ProviderKind.fromConfigOrNull("gemini"));
    }
}
