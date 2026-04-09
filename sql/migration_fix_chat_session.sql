-- ============================================================
-- PostgreSQL Migration: 修复 ChatSession 表
-- ai-knowledge-base 项目数据库修复
-- ============================================================

-- 1. 添加 user_id 列（如果不存在）
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'chat_session' AND column_name = 'user_id'
    ) THEN
        ALTER TABLE chat_session ADD COLUMN user_id UUID;
        RAISE NOTICE '✓ Added user_id column to chat_session';
    ELSE
        RAISE NOTICE '✓ user_id column already exists';
    END IF;
END $$;

-- 2. 添加 knowledge_base_ids 列（多知识库支持）
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'chat_session' AND column_name = 'knowledge_base_ids'
    ) THEN
        ALTER TABLE chat_session ADD COLUMN knowledge_base_ids VARCHAR(1000);
        RAISE NOTICE '✓ Added knowledge_base_ids column to chat_session';
    ELSE
        RAISE NOTICE '✓ knowledge_base_ids column already exists';
    END IF;
END $$;

-- 3. 更新现有记录的 user_id（如果为 NULL）
-- 策略：将 user_id 设置为与 knowledge_base_id 相同的值（临时方案）
UPDATE chat_session 
SET user_id = knowledge_base_id::UUID 
WHERE user_id IS NULL AND knowledge_base_id IS NOT NULL;

-- 如果 knowledge_base_id 也是 NULL，设置为默认管理员的 ID
UPDATE chat_session 
SET user_id = (
    SELECT id FROM users WHERE role = 'ADMIN' LIMIT 1
) 
WHERE user_id IS NULL;

-- 4. 设置 NOT NULL 约束
DO $$
BEGIN
    -- 先移除可能存在的空值
    IF EXISTS (SELECT 1 FROM chat_session WHERE user_id IS NULL) THEN
        RAISE WARNING 'Some chat_session records still have NULL user_id';
    ELSE
        ALTER TABLE chat_session ALTER COLUMN user_id SET NOT NULL;
        RAISE NOTICE '✓ Set user_id NOT NULL constraint';
    END IF;
END $$;

-- 5. 创建索引
CREATE INDEX IF NOT EXISTS idx_chat_session_user_id ON chat_session(user_id);
CREATE INDEX IF NOT EXISTS idx_chat_session_kb_id ON chat_session(knowledge_base_id);

-- ============================================================
-- 修复 Documents 表
-- ============================================================

-- 添加 owner_id 列（如果不存在）
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'documents' AND column_name = 'owner_id'
    ) THEN
        ALTER TABLE documents ADD COLUMN owner_id UUID;
        RAISE NOTICE '✓ Added owner_id column to documents';
    ELSE
        RAISE NOTICE '✓ owner_id column already exists in documents';
    END IF;
END $$;

-- 更新现有记录的 owner_id
UPDATE documents SET owner_id = (
    SELECT user_id FROM knowledge_bases WHERE knowledge_bases.id = documents.knowledge_base_id
) WHERE owner_id IS NULL;

-- ============================================================
-- 验证修复结果
-- ============================================================

-- 查看 chat_session 表结构
SELECT '=== Chat Session Table Structure ===' as info;
SELECT column_name, data_type, is_nullable, column_default
FROM information_schema.columns 
WHERE table_name = 'chat_session'
ORDER BY ordinal_position;

-- 查看 documents 表结构
SELECT '=== Documents Table Structure ===' as info;
SELECT column_name, data_type, is_nullable, column_default
FROM information_schema.columns 
WHERE table_name = 'documents'
ORDER BY ordinal_position;

-- 检查是否有空值
SELECT '=== Check NULL values ===' as info;
SELECT 
    'chat_session with NULL user_id' as check_name,
    COUNT(*) as count
FROM chat_session WHERE user_id IS NULL
UNION ALL
SELECT 
    'documents with NULL owner_id' as check_name,
    COUNT(*) as count
FROM documents WHERE owner_id IS NULL;

SELECT '✓ Migration completed successfully!' as result;
