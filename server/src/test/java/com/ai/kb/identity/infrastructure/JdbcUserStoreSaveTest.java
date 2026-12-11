package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcUserStoreSaveTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_user_save;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    private JdbcUserStore store() {
        jdbc.execute("DROP TABLE IF EXISTS kb_user");
        jdbc.execute("CREATE TABLE kb_user (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "username TEXT NOT NULL UNIQUE, password_hash TEXT NOT NULL, role TEXT NOT NULL, "
                + "status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        return new JdbcUserStore(jdbc);
    }

    @Test
    void savesAndFindsUser() {
        JdbcUserStore store = store();
        UserAccount account = new UserAccount("u-new", "t-new", "alice", "HASH", TenantRole.ADMIN, "ACTIVE");

        store.save(account);

        UserAccount found = store.findByUsername("alice").orElseThrow();
        assertEquals("u-new", found.userId());
        assertEquals("t-new", found.tenantId());
        assertEquals(TenantRole.ADMIN, found.role());
        assertTrue(store.existsByUsername("alice"));
        assertFalse(store.existsByUsername("ghost"));
    }
}
