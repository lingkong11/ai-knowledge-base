package com.ai.kb.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 数据库初始化与修复脚本
 *
 * 应用启动时自动执行，确保数据库 Schema 正确
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        log.info("========== 数据库初始化开始 ==========");

        try {
            fixChatSessionTable();
            fixDocumentsTable();
            verifyTables();
        } catch (Exception e) {
            log.error("数据库初始化失败: {}", e.getMessage(), e);
        }

        log.info("========== 数据库初始化完成 ==========");
    }

    /**
     * 修复 ChatSession 表
     */
    private void fixChatSessionTable() {
        log.info("检查 chat_session 表...");

        // 检查 user_id 列是否存在
        String checkColumnSql = """
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name = 'chat_session' AND column_name = 'user_id'
            """;

        Integer count = jdbcTemplate.queryForObject(checkColumnSql, Integer.class);

        if (count == null || count == 0) {
            log.info("添加 user_id 列到 chat_session...");
            jdbcTemplate.execute("ALTER TABLE chat_session ADD COLUMN user_id UUID");
        }

        // 检查 knowledge_base_ids 列
        String checkMultiKbSql = """
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name = 'chat_session' AND column_name = 'knowledge_base_ids'
            """;

        Integer multiKbCount = jdbcTemplate.queryForObject(checkMultiKbSql, Integer.class);
        if (multiKbCount == null || multiKbCount == 0) {
            log.info("添加 knowledge_base_ids 列到 chat_session...");
            jdbcTemplate.execute("ALTER TABLE chat_session ADD COLUMN knowledge_base_ids VARCHAR(1000)");
        }

        // 更新现有的 NULL user_id
        log.info("更新现有的 NULL user_id...");

        // 先尝试从 knowledge_base_id 获取
        jdbcTemplate.execute("""
            UPDATE chat_session SET user_id = knowledge_base_id::UUID
            WHERE user_id IS NULL AND knowledge_base_id IS NOT NULL
            """);

        // 如果还有 NULL，设置为默认管理员
        jdbcTemplate.execute("""
            UPDATE chat_session SET user_id = (
                SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1
            )
            WHERE user_id IS NULL
            """);

        // 设置 NOT NULL 约束
        try {
            jdbcTemplate.execute("ALTER TABLE chat_session ALTER COLUMN user_id SET NOT NULL");
            log.info("✓ user_id NOT NULL 约束已设置");
        } catch (Exception e) {
            log.warn("设置 NOT NULL 约束失败，可能还有 NULL 值: {}", e.getMessage());
        }

        // 创建索引
        try {
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_chat_session_user_id ON chat_session(user_id)");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_chat_session_kb_id ON chat_session(knowledge_base_id)");
            log.info("✓ 索引创建完成");
        } catch (Exception e) {
            log.warn("索引创建失败: {}", e.getMessage());
        }

        log.info("✓ chat_session 表修复完成");
    }

    /**
     * 修复 Documents 表
     */
    private void fixDocumentsTable() {
        log.info("检查 documents 表...");

        // 检查 owner_id 列
        String checkSql = """
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name = 'documents' AND column_name = 'owner_id'
            """;

        Integer count = jdbcTemplate.queryForObject(checkSql, Integer.class);
        if (count == null || count == 0) {
            log.info("添加 owner_id 列到 documents...");
            jdbcTemplate.execute("ALTER TABLE documents ADD COLUMN owner_id UUID");
        }

        // 更新现有的 NULL owner_id
        jdbcTemplate.execute("""
            UPDATE documents SET owner_id = (
                SELECT user_id FROM knowledge_bases
                WHERE knowledge_bases.id = documents.knowledge_base_id
                LIMIT 1
            )
            WHERE owner_id IS NULL
            """);

        log.info("✓ documents 表修复完成");
    }

    /**
     * 验证表结构
     */
    private void verifyTables() {
        log.info("验证表结构...");

        String verifySql = """
            SELECT column_name, data_type, is_nullable
            FROM information_schema.columns
            WHERE table_name = 'chat_session'
            ORDER BY ordinal_position
            """;

        List<Map<String, Object>> columns = jdbcTemplate.queryForList(verifySql);
        log.info("chat_session 表结构:");
        for (Map<String, Object> col : columns) {
            log.info("  - {} ({}) {}", col.get("column_name"), col.get("data_type"), col.get("is_nullable"));
        }

        // 检查是否有空值
        String nullCheckSql = "SELECT COUNT(*) FROM chat_session WHERE user_id IS NULL";
        Integer nullCount = jdbcTemplate.queryForObject(nullCheckSql, Integer.class);
        if (nullCount != null && nullCount > 0) {
            log.error("⚠️ chat_session 表仍有 {} 条 user_id 为 NULL 的记录!", nullCount);
        } else {
            log.info("✓ chat_session 表 user_id 无空值");
        }
    }
}
