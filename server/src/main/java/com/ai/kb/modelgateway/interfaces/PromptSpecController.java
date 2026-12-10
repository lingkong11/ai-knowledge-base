package com.ai.kb.modelgateway.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.identity.domain.AuthPrincipal;
import com.ai.kb.identity.interfaces.AuthDtos;
import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.modelgateway.domain.PromptSpecStore;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/prompt-specs")
public class PromptSpecController {

    private final PromptSpecStore store;
    private final TenantResolver tenantResolver;

    public PromptSpecController(PromptSpecStore store, TenantResolver tenantResolver) {
        this.store = store;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping
    public PromptSpecDtos.ListResponse list() {
        return new PromptSpecDtos.ListResponse(store.all().stream()
                .map(PromptSpecDtos.SpecDto::of).toList());
    }

    @PutMapping("/current")
    public ResponseEntity<?> select(@RequestBody PromptSpecDtos.SelectRequest request) {
        AuthPrincipal principal = tenantResolver.principalOrNull();
        if (principal == null || principal.role() != TenantRole.ADMIN) {
            return ResponseEntity.status(403).body(new AuthDtos.ErrorDto("仅管理员可修改"));
        }
        if (request.code() == null || store.findByCode(request.code()).isEmpty()) {
            return ResponseEntity.badRequest().body(new AuthDtos.ErrorDto("未知预设 code"));
        }
        store.select(principal.tenantId(), request.code());
        return ResponseEntity.ok(new PromptSpecDtos.SelectResponse(request.code()));
    }
}
