package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PrincipalProvider;
import com.ai.kb.identity.domain.TenantRole;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantResolverTest {

    @Test
    void principalTenantOverridesRequestBody() {
        PrincipalProvider provider = () -> Optional.of(
                new AuthPrincipal("u1", "t-token", "admin", TenantRole.ADMIN));
        TenantResolver resolver = new TenantResolver(provider, true);

        assertEquals("t-token", resolver.currentTenantId("t-body"));
    }

    @Test
    void missingPrincipalRejectedWhenAuthEnabled() {
        TenantResolver resolver = new TenantResolver(Optional::empty, true);
        assertThrows(IllegalStateException.class, () -> resolver.currentTenantId("t-body"));
    }

    @Test
    void requestBodyTenantUsedOnlyWhenAuthDisabled() {
        TenantResolver resolver = new TenantResolver(Optional::empty, false);
        assertEquals("t-body", resolver.currentTenantId("t-body"));
    }
}
