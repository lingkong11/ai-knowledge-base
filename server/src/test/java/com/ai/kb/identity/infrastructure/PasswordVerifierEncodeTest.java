package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.PasswordVerifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordVerifierEncodeTest {

    private final PasswordVerifier verifier = new BcryptPasswordVerifier();

    @Test
    void encodedHashRoundTrips() {
        String hash = verifier.encode("Admin@123");

        assertNotEquals("Admin@123", hash);
        assertTrue(verifier.matches("Admin@123", hash));
        assertFalse(verifier.matches("wrong", hash));
    }

    @Test
    void blankInputsRejected() {
        assertFalse(verifier.matches("Admin@123", null));
        assertThrows(IllegalArgumentException.class, () -> verifier.encode("  "));
    }
}
