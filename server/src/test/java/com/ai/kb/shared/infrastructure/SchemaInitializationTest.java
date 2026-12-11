package com.ai.kb.shared.infrastructure;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaInitializationTest {

    private String classpathText(String name) throws IOException {
        try (InputStream in = getClass().getResourceAsStream(name)) {
            assertNotNull(in, "classpath 资源不存在: " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void applicationEnablesSqlInit() throws IOException {
        String yml = classpathText("/application.yml");
        assertTrue(yml.contains("sql:"), "application.yml 应包含 spring.sql 配置段");
        assertTrue(yml.contains("init:"), "application.yml 应包含 spring.sql.init 配置段");
        assertTrue(yml.contains("mode:") && yml.contains("always"),
                "spring.sql.init.mode 应配置为 always");
        assertTrue(yml.contains("schema-locations:") && yml.contains("classpath:schema.sql"),
                "应指向 classpath:schema.sql");
    }

    @Test
    void schemaSqlExistsAndIsIdempotent() throws IOException {
        String sql = classpathText("/schema.sql");
        assertTrue(sql.contains("CREATE EXTENSION IF NOT EXISTS vector"),
                "schema.sql 应幂等安装 pgvector 扩展");

        String[] tables = {"kb_user", "kb_tenant", "prompt_spec", "api_call_log",
                "knowledge_base", "document", "document_chunk"};
        for (String table : tables) {
            assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS " + table),
                    "schema.sql 缺少幂等建表: " + table);
        }
        assertTrue(sql.contains("hnsw"), "schema.sql 应包含 hnsw 向量索引");
        assertTrue(sql.contains("ON CONFLICT"), "种子数据应幂等（ON CONFLICT DO NOTHING）");
        assertFalse(sql.contains("DROP TABLE"), "schema.sql 不得包含 DROP TABLE");
    }
}
