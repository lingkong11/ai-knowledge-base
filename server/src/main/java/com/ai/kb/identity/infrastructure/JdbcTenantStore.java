package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.application.TenantStore;
import org.springframework.jdbc.core.JdbcTemplate;

public class JdbcTenantStore implements TenantStore {

    private final JdbcTemplate jdbc;

    public JdbcTenantStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String tenantId) {
        jdbc.update("INSERT INTO kb_tenant (id) VALUES (?)", tenantId);
    }
}
