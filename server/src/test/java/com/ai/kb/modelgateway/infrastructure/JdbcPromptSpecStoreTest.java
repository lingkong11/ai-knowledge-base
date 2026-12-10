package com.ai.kb.modelgateway.infrastructure;

import com.ai.kb.modelgateway.domain.StoredPromptSpec;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcPromptSpecStoreTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_prompt_spec;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    private JdbcPromptSpecStore store() {
        jdbc.execute("DROP TABLE IF EXISTS kb_tenant");
        jdbc.execute("DROP TABLE IF EXISTS prompt_spec");
        jdbc.execute("CREATE TABLE prompt_spec (code TEXT PRIMARY KEY, role TEXT NOT NULL, "
                + "task TEXT NOT NULL, context_label TEXT NOT NULL, format TEXT NOT NULL, "
                + "description TEXT NOT NULL DEFAULT '', updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE kb_tenant (id TEXT PRIMARY KEY, "
                + "prompt_spec_code TEXT NOT NULL DEFAULT 'KB_ASSISTANT', "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.update("INSERT INTO prompt_spec (code, role, task, context_label, format, description) "
                + "VALUES (?, ?, ?, ?, ?, ?)", "KB_ASSISTANT", "知识库助手", "答制度", "制度片段", "简洁", "默认");
        jdbc.update("INSERT INTO prompt_spec (code, role, task, context_label, format, description) "
                + "VALUES (?, ?, ?, ?, ?, ?)", "SUPPORT_AGENT", "客服助手", "答咨询", "参考话术", "分点", "客服");
        jdbc.update("INSERT INTO prompt_spec (code, role, task, context_label, format, description) "
                + "VALUES (?, ?, ?, ?, ?, ?)", "TECH_WRITER", "技术助手", "答运维", "技术文档", "编号", "技术");
        jdbc.update("INSERT INTO kb_tenant (id) VALUES (?)", "t1");
        return new JdbcPromptSpecStore(jdbc);
    }

    @Test
    void threePresetsLoaded() {
        List<StoredPromptSpec> all = store().all();
        assertEquals(3, all.size());
    }

    @Test
    void findByCodeReturnsPreset() {
        Optional<StoredPromptSpec> found = store().findByCode("SUPPORT_AGENT");
        assertTrue(found.isPresent());
        assertEquals("客服助手", found.get().role());
        assertEquals("参考话术", found.get().contextLabel());
    }

    @Test
    void databaseChangeVisibleWithoutRestart() {
        JdbcPromptSpecStore store = store();
        jdbc.update("UPDATE prompt_spec SET role = ? WHERE code = ?", "新客服角色", "SUPPORT_AGENT");
        assertEquals("新客服角色", store.findByCode("SUPPORT_AGENT").orElseThrow().role());
    }

    @Test
    void tenantSelectionRoundTrip() {
        JdbcPromptSpecStore store = store();
        assertEquals(Optional.of("KB_ASSISTANT"), store.selectedCode("t1"));
        store.select("t1", "TECH_WRITER");
        assertEquals(Optional.of("TECH_WRITER"), store.selectedCode("t1"));
    }

    @Test
    void unknownTenantReturnsEmpty() {
        assertTrue(store().selectedCode("ghost").isEmpty());
    }
}
