package com.ai.kb.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 数据库初始化与修复脚本
 *
 * 应用启动时自动执行，确保数据库 Schema 正确
 * 支持 Hibernateddl-auto=update 无法处理的情况（新增列到已有表）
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
            // 1. 确保所有表存在
            ensureTablesExist();

            // 2. 修复 chat_session 表
            fixChatSessionTable();

            // 3. 修复 documents 表
            fixDocumentsTable();

            // 4. 验证修复结果
            verifyTables();
        } catch (Exception e) {
            log.error("数据库初始化失败: {}", e.getMessage(), e);
        }

        log.info("========== 数据库初始化完成 ==========");
    }

    /**
     * 确保所有必要的表存在
     */
    private void ensureTablesExist() {
        log.info("检查必要的表是否存在...");

        // 检查 users 表
        if (!tableExists("users")) {
            log.warn("users 表不存在，请确保 Hibernate ddl-auto=update 正常工作");
        }

        // 检查 knowledge_base 表
        if (!tableExists("knowledge_base")) {
            log.warn("knowledge_base 表不存在，请确保 Hibernate ddl-auto=update 正常工作");
        }

        // 检查 document 表（不是 documents！）
        if (!tableExists("document")) {
            log.warn("document 表不存在，请确保 Hibernate ddl-auto=update 正常工作");
        }

        // 检查 chat_session 表
        if (!tableExists("chat_session")) {
            log.warn("chat_session 表不存在，请确保 Hibernate ddl-auto=update 正常工作");
        }
    }

    /**
     * 检查表是否存在
     */
    private boolean tableExists(String tableName) {
        try {
            String sql = """
                SELECT COUNT(*) FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name = ?
                """;
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, tableName);
            return count != null && count > 0;
        } catch (Exception e) {
            log.warn("检查表 {} 是否存在时出错: {}", tableName, e.getMessage());
            return false;
        }
    }

    /**
     * 检查列是否存在
     */
    private boolean columnExists(String tableName, String columnName) {
        try {
            String sql = """
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_name = ? AND column_name = ?
                """;
            Integer count = jdbcTemplate.queryForObject(sql, Integer.class, tableName, columnName);
            return count != null && count > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 修复 ChatSession 表
     */
    private void fixChatSessionTable() {
        if (!tableExists("chat_session")) {
            log.warn("chat_session 表不存在，跳过修复");
            return;
        }

        log.info("检查并修复 chat_session 表...");

        // 1. 添加 user_id 列（如果不存在）
        if (!columnExists("chat_session", "user_id")) {
            log.info("添加 user_id 列到 chat_session...");
            jdbcTemplate.execute("ALTER TABLE chat_session ADD COLUMN user_id UUID");
            log.info("✓ user_id 列已添加");
        } else {
            log.info("✓ user_id 列已存在");
        }

        // 2. 添加 knowledge_base_ids 列（多知识库支持）
        if (!columnExists("chat_session", "knowledge_base_ids")) {
            log.info("添加 knowledge_base_ids 列到 chat_session...");
            jdbcTemplate.execute("ALTER TABLE chat_session ADD COLUMN knowledge_base_ids VARCHAR(1000)");
            log.info("✓ knowledge_base_ids 列已添加");
        } else {
            log.info("✓ knowledge_base_ids 列已存在");
        }

        // 3. 更新现有的 NULL user_id
        log.info("更新现有的 NULL user_id...");

        // 策略1：从 knowledge_base_id 获取
        try {
            int updated = jdbcTemplate.update("""
                UPDATE chat_session SET user_id = knowledge_base_id::UUID
                WHERE user_id IS NULL AND knowledge_base_id IS NOT NULL
                """);
            log.info("从 knowledge_base_id 更新了 {} 条记录", updated);
        } catch (Exception e) {
            log.warn("从 knowledge_base_id 更新失败: {}", e.getMessage());
        }

        // 策略2：从管理员获取（兜底）
        try {
            int updated = jdbcTemplate.update("""
                UPDATE chat_session SET user_id = (
                    SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1
                )
                WHERE user_id IS NULL
                """);
            log.info("从管理员更新了 {} 条记录", updated);
        } catch (Exception e) {
            log.warn("从管理员更新失败: {}", e.getMessage());
        }

        // 4. 设置 NOT NULL 约束
        try {
            // 先检查是否还有 NULL
            Integer nullCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_session WHERE user_id IS NULL", Integer.class);

            if (nullCount != null && nullCount == 0) {
                // 没有 NULL 值，可以设置 NOT NULL
                try {
                    jdbcTemplate.execute("ALTER TABLE chat_session ALTER COLUMN user_id SET NOT NULL");
                    log.info("✓ user_id NOT NULL 约束已设置");
                } catch (Exception e) {
                    log.warn("设置 NOT NULL 约束失败: {}", e.getMessage());
                }
            } else {
                log.warn("⚠️ chat_session 表仍有 {} 条 user_id 为 NULL 的记录，无法设置 NOT NULL", nullCount);
            }
        } catch (Exception e) {
            log.warn("检查 NULL 值失败: {}", e.getMessage());
        }

        // 5. 创建索引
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
        // 注意：表名是 document（单数）
        if (!tableExists("document")) {
            log.warn("document 表不存在，跳过修复");
            return;
        }

        log.info("检查并修复 document 表...");

        // 添加 owner_id 列（如果不存在）
        if (!columnExists("document", "owner_id")) {
            log.info("添加 owner_id 列到 document...");
            jdbcTemplate.execute("ALTER TABLE document ADD COLUMN owner_id UUID");
            log.info("✓ owner_id 列已添加");
        } else {
            log.info("✓ owner_id 列已存在");
        }

        // 更新现有的 NULL owner_id
        try {
            int updated = jdbcTemplate.update("""
                UPDATE document SET owner_id = (
                    SELECT user_id FROM knowledge_base
                    WHERE knowledge_base.id = document.knowledge_base_id
                    LIMIT 1
                )
                WHERE owner_id IS NULL
                """);
            log.info("更新了 {} 条 document owner_id", updated);
        } catch (Exception e) {
            log.warn("更新 owner_id 失败: {}", e.getMessage());
        }

        log.info("✓ document 表修复完成");
    }

    /**
     * 验证表结构
     */
    private void verifyTables() {
        log.info("验证表结构...");

        String[] tables = {"chat_session", "document", "knowledge_base", "users"};

        for (String table : tables) {
            if (!tableExists(table)) {
                log.error("⚠️ 表 {} 不存在！", table);
                continue;
            }

            try {
                String verifySql = """
                    SELECT column_name, data_type, is_nullable
                    FROM information_schema.columns
                    WHERE table_name = ?
                    ORDER BY ordinal_position
                    """;

                List<Map<String, Object>> columns = jdbcTemplate.queryForList(verifySql, table);
                log.info("表 {} 结构:", table);
                for (Map<String, Object> col : columns) {
                    log.info("  - {} ({}) {}", col.get("column_name"), col.get("data_type"), col.get("is_nullable"));
                }
            } catch (Exception e) {
                log.warn("验证表 {} 结构失败: {}", table, e.getMessage());
            }
        }
    }
}
