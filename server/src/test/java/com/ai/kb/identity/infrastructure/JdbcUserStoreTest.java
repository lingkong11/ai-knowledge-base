package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcUserStoreTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_identity_user;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    private JdbcUserStore store() {
        jdbc.execute("DROP TABLE IF EXISTS kb_user");
        jdbc.execute("CREATE TABLE kb_user (id TEXT PRIMARY KEY, tenant_id TEXT NOT NULL, "
                + "username TEXT NOT NULL UNIQUE, password_hash TEXT NOT NULL, role TEXT NOT NULL, "
                + "status TEXT NOT NULL DEFAULT 'ACTIVE', created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO kb_user (id, tenant_id, username, password_hash, role) "
                + "VALUES (?, ?, ?, ?, ?)", "u1", "t1", "admin", "HASH", "ADMIN");
        return new JdbcUserStore(jdbc);
    }

    @Test
    void findsUserByUsername() {
        Optional<UserAccount> found = store().findByUsername("admin");

        assertTrue(found.isPresent());
        assertEquals("u1", found.get().userId());
        assertEquals("t1", found.get().tenantId());
        assertEquals(TenantRole.ADMIN, found.get().role());
    }

    @Test
    void missingUserReturnsEmpty() {
        assertTrue(store().findByUsername("ghost").isEmpty());
    }
}
