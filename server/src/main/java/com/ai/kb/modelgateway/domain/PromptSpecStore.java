package com.ai.kb.modelgateway.domain;

import java.util.List;
import java.util.Optional;

public interface PromptSpecStore {
    Optional<StoredPromptSpec> findByCode(String code);

    List<StoredPromptSpec> all();

    Optional<String> selectedCode(String tenantId);

    void select(String tenantId, String code);
}
