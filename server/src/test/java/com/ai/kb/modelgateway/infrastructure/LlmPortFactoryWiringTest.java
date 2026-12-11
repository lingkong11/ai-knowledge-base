package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.application.MeteringLlmPort;
import com.ai.kb.modelgateway.application.ResilienceLlmPort;
import com.ai.kb.shared.application.TokenMeter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LlmPortFactoryWiringTest {

    @Test
    void llmPortIsWrappedInOrder() {
        LlmPortFactory factory = new LlmPortFactory(
                new LlmProperties(null, null, null, null, null, null),
                new ResilienceProperties(4, 50f, 5, 30_000, 20, 2),
                new TokenMeter());

        var port = factory.llmPort();

        assertInstanceOf(MeteringLlmPort.class, port);
        assertInstanceOf(ResilienceLlmPort.class, ((MeteringLlmPort) port).delegate());
    }
}
