package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.PromptSpecStore;
import com.ai.kb.modelgateway.domain.StoredPromptSpec;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Optional;

/**
 * 每次读取直接查库，保证管理端点改库后下一次渲染即生效。
 */
public class JdbcPromptSpecStore implements PromptSpecStore {

    private final JdbcTemplate jdbc;

    public JdbcPromptSpecStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StoredPromptSpec> findByCode(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("SELECT code, role, task, context_label, format, description "
                        + "FROM prompt_spec WHERE code = ?",
                (rs, rowNum) -> new StoredPromptSpec(
                        rs.getString("code"), rs.getString("role"), rs.getString("task"),
                        rs.getString("context_label"), rs.getString("format"),
                        rs.getString("description")),
                code).stream().findFirst();
    }

    @Override
    public List<StoredPromptSpec> all() {
        return jdbc.query("SELECT code, role, task, context_label, format, description "
                        + "FROM prompt_spec ORDER BY code",
                (rs, rowNum) -> new StoredPromptSpec(
                        rs.getString("code"), rs.getString("role"), rs.getString("task"),
                        rs.getString("context_label"), rs.getString("format"),
                        rs.getString("description")));
    }

    @Override
    public Optional<String> selectedCode(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("SELECT prompt_spec_code FROM kb_tenant WHERE id = ?",
                (rs, rowNum) -> rs.getString(1), tenantId).stream().findFirst();
    }

    @Override
    public void select(String tenantId, String code) {
        jdbc.update("UPDATE kb_tenant SET prompt_spec_code = ? WHERE id = ?", code, tenantId);
        if (jdbc.update("INSERT INTO kb_tenant (id, prompt_spec_code) SELECT ?, ? "
                + "WHERE NOT EXISTS (SELECT 1 FROM kb_tenant WHERE id = ?)", tenantId, code, tenantId) < 0) {
            throw new IllegalStateException("租户配置写入失败");
        }
    }
}
