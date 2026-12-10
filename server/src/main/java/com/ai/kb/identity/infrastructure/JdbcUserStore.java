package com.ai.kb.identity.infrastructure;

import com.ai.kb.identity.domain.TenantRole;
import com.ai.kb.identity.domain.UserAccount;
import com.ai.kb.identity.domain.UserStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

public class JdbcUserStore implements UserStore {

    private final JdbcTemplate jdbc;

    public JdbcUserStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UserAccount> findByUsername(String username) {
        return jdbc.query("SELECT id, tenant_id, username, password_hash, role, status "
                        + "FROM kb_user WHERE username = ?",
                (rs, rowNum) -> new UserAccount(
                        rs.getString("id"),
                        rs.getString("tenant_id"),
                        rs.getString("username"),
                        rs.getString("password_hash"),
                        TenantRole.valueOf(rs.getString("role")),
                        rs.getString("status")),
                username).stream().findFirst();
    }
}
