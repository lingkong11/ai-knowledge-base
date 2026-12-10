package com.ai.kb.shared.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallLogStore;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 调用链查询：按 traceId 返回当前租户的全部节点，时间升序。
 */
@RestController
@RequestMapping("/api/logs")
public class CallLogController {

    private final CallLogStore store;
    private final TenantResolver tenantResolver;

    public CallLogController(CallLogStore store, TenantResolver tenantResolver) {
        this.store = store;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping
    public List<CallLog> byTraceId(@RequestParam(required = false) String traceId) {
        if (traceId == null || traceId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "traceId 必填");
        }
        String tenantId = tenantResolver.principalOrNull() == null
                ? "" : tenantResolver.principalOrNull().tenantId();
        return store.findByTraceId(traceId, tenantId);
    }
}
