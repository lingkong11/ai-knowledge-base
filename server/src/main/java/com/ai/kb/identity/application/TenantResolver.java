package com.ai.kb.identity.application;

import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.domain.PrincipalProvider;
import com.ai.kb.shared.domain.BusinessConstants;

/**
 * 租户唯一来源。鉴权开启时只认 principal；关闭时仅用于本地无鉴权调试兼容请求体。
 */
public class TenantResolver {

    private final PrincipalProvider principalProvider;
    private final boolean authEnabled;

    public TenantResolver(PrincipalProvider principalProvider, boolean authEnabled) {
        this.principalProvider = principalProvider;
        this.authEnabled = authEnabled;
    }

    public String currentTenantId(String requestedTenantId) {
        return principalProvider.current()
                .map(AuthPrincipal::tenantId)
                .orElseGet(() -> {
                    if (authEnabled) {
                        throw new IllegalStateException(BusinessConstants.ERR_NOT_AUTHENTICATED);
                    }
                    return requestedTenantId;
                });
    }

    public AuthPrincipal requirePrincipal() {
        return principalProvider.current()
                .orElseThrow(() -> new IllegalStateException(BusinessConstants.ERR_NOT_AUTHENTICATED));
    }

    public AuthPrincipal principalOrNull() {
        return principalProvider.current().orElse(null);
    }
}
