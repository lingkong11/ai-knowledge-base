package com.ai.kb.service;

import com.ai.kb.repository.ChatMessageRepository;
import com.ai.kb.repository.ChatSessionRepository;
import com.ai.kb.service.StatisticsService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RAGServiceStreamParseTest {

    private final RAGService service = new RAGService(
            Mockito.mock(ChatSessionRepository.class),
            Mockito.mock(ChatMessageRepository.class),
            Mockito.mock(EmbeddingService.class),
            Mockito.mock(StatisticsService.class),
            Mockito.mock(ModelConfigService.class));

    private String extract(String payload) throws Exception {
        Method m = RAGService.class.getDeclaredMethod("extractDelta", String.class);
        m.setAccessible(true);
        return (String) m.invoke(service, payload);
    }

    @Test
    void parsesOpenAiCompatibleDelta() throws Exception {
        assertEquals("你好", extract("{\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}"));
    }

    @Test
    void parsesNonStreamingMessageFallback() throws Exception {
        assertEquals("全文", extract("{\"choices\":[{\"message\":{\"content\":\"全文\"}}]}"));
    }

    @Test
    void returnsNullForMalformedOrEmptyPayload() throws Exception {
        assertNull(extract("not-json"));
        assertNull(extract("{\"choices\":[]}"));
        assertNull(extract("{\"choices\":[{\"delta\":{}}]}"));
    }
}
