package com.ai.kb.shared.interfaces;

import com.ai.kb.modelgateway.application.LlmRejectedException;
import com.ai.kb.shared.domain.DegradeReason;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void rateLimitedMapsTo429() {
        ResponseEntity<Map<String, String>> response = handler.handle(
                new LlmRejectedException(DegradeReason.RATE_LIMITED, "too many calls"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals("RATE_LIMITED", response.getBody().get("error"));
    }

    @Test
    void circuitOpenMapsTo503() {
        ResponseEntity<Map<String, String>> response = handler.handle(
                new LlmRejectedException(DegradeReason.CIRCUIT_OPEN, "circuit open"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("CIRCUIT_OPEN", response.getBody().get("error"));
    }
}
