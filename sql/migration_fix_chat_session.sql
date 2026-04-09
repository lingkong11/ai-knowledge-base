-- ============================================================
-- PostgreSQL Migration: 修复 Schema 问题
-- ai-knowledge-base 项目数据库修复
-- 注意：Document 表名是 document（单数），不是 documents
-- ============================================================

-- ============================================================
-- 1. ChatSession 表修复
-- ============================================================

-- 检查 chat_session 表是否存在
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables 
        WHERE table_name = 'chat_session'
    ) THEN
        RAISE NOTICE 'chat_session 表不存在，请确保 Hibernate ddl-auto=update 已创建该表';
    ELSE
        RAISE NOTICE 'chat_session 表存在，开始修复...';
        
        -- 添加 user_id 列（如果不存在）
        IF NOT EXISTS (
            SELECT 1 FROM information_schema.columns 
            WHERE table_name = 'chat_session' AND column_name = 'user_id'
        ) THEN
            ALTER TABLE chat_session ADD COLUMN user_id UUID;
            RAISE NOTICE '✓ Added user_id column';
        ELSE
            RAISE NOTICE '✓ user_id column already exists';
        END IF;

        -- 添加 knowledge_base_ids 列（多知识库支持）
        IF NOT EXISTS (
            SELECT 1 FROM information_schema.columns 
            WHERE table_name = 'chat_session' AND column_name = 'knowledge_base_ids'
        ) THEN
            ALTER TABLE chat_session ADD COLUMN knowledge_base_ids VARCHAR(1000);
            RAISE NOTICE '✓ Added knowledge_base_ids column';
        ELSE
            RAISE NOTICE '✓ knowledge_base_ids column already exists';
        END IF;

        -- 更新现有的 NULL user_id
        -- 策略1：从 knowledge_base_id 获取
        UPDATE chat_session 
        SET user_id = knowledge_base_id::UUID 
        WHERE user_id IS NULL AND knowledge_base_id IS NOT NULL;

        -- 策略2：从管理员获取（兜底）
        UPDATE chat_session 
        SET user_id = (
            SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1
        ) 
        WHERE user_id IS NULL;

        -- 检查是否还有 NULL
        IF NOT EXISTS (SELECT 1 FROM chat_session WHERE user_id IS NULL) THEN
            ALTER TABLE chat_session ALTER COLUMN user_id SET NOT NULL;
            RAISE NOTICE '✓ Set user_id NOT NULL';
        ELSE
            RAISE WARNING '⚠️ 仍有 user_id 为 NULL 的记录，保留 NULL';
        END IF;

        -- 创建索引
        CREATE INDEX IF NOT EXISTS idx_chat_session_user_id ON chat_session(user_id);
        CREATE INDEX IF NOT EXISTS idx_chat_session_kb_id ON chat_session(knowledge_base_id);
        
        RAISE NOTICE '✓ chat_session 修复完成';
    END IF;
END $$;

-- ============================================================
-- 2. Document 表修复（注意：表名是 document 不是 documents）
-- ============================================================

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.tables 
        WHERE table_name = 'document'
    ) THEN
        RAISE NOTICE 'document 表不存在，请确保 Hibernate ddl-auto=update 已创建该表';
    ELSE
        RAISE NOTICE 'document 表存在，开始修复...';

        -- 添加 owner_id 列（如果不存在）
        IF NOT EXISTS (
            SELECT 1 FROM information_schema.columns 
            WHERE table_name = 'document' AND column_name = 'owner_id'
        ) THEN
            ALTER TABLE document ADD COLUMN owner_id UUID;
            RAISE NOTICE '✓ Added owner_id column';
        ELSE
            RAISE NOTICE '✓ owner_id column already exists';
        END IF;

        -- 更新现有的 NULL owner_id
        UPDATE document SET owner_id = (
            SELECT user_id FROM knowledge_base
            WHERE knowledge_base.id = document.knowledge_base_id
            LIMIT 1
        )
        WHERE owner_id IS NULL;

        RAISE NOTICE '✓ document 修复完成';
    END IF;
END $$;

-- ============================================================
-- 3. 验证结果
-- ============================================================

-- 查看 chat_session 表结构
SELECT '=== Chat Session Table ===' as info;
SELECT column_name, data_type, is_nullable
FROM information_schema.columns 
WHERE table_name = 'chat_session'
ORDER BY ordinal_position;

-- 查看 document 表结构
SELECT '=== Document Table ===' as info;
SELECT column_name, data_type, is_nullable
FROM information_schema.columns 
WHERE table_name = 'document'
ORDER BY ordinal_position;

-- 检查空值
SELECT '=== NULL Value Check ===' as info;
SELECT 
    'chat_session with NULL user_id' as check_item,
    COUNT(*) as count
FROM chat_session WHERE user_id IS NULL
UNION ALL
SELECT 
    'document with NULL owner_id' as check_item,
    COUNT(*) as count
FROM document WHERE owner_id IS NULL;

SELECT '✓ Migration completed!' as result;
