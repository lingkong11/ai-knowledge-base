-- AI 知识库系统 — PostgreSQL 初始化脚本
-- 由 docker-compose.yml 挂载到 /docker-entrypoint-initdb.d/01-init.sql
-- 仅在数据卷首次创建时执行；已存在的数据卷不会重复执行。

-- 1. pgvector 扩展（向量相似度检索）
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. 向量列固定 1536 维：pgvector 要求同表所有向量等长，
--    而百炼 text-embedding-v3 输出 1024 维，切换 provider 前必须 ALTER COLUMN 并重建索引。
CREATE TABLE IF NOT EXISTS document_embedding (
    chunk_id       UUID PRIMARY KEY,
    knowledge_base_id UUID NOT NULL,
    document_id    UUID NOT NULL,
    model          VARCHAR(64)  NOT NULL,
    dimension      INTEGER      NOT NULL,
    embedding      vector(1536) NOT NULL,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_doc_embedding_kb ON document_embedding (knowledge_base_id);
CREATE INDEX IF NOT EXISTS idx_doc_embedding_doc ON document_embedding (document_id);
-- 余弦相似度索引（HNSW）：数据量上千后显著加速检索
CREATE INDEX IF NOT EXISTS idx_doc_embedding_vector
    ON document_embedding USING hnsw (embedding vector_cosine_ops);

-- 3. 提示
DO $$
BEGIN
    RAISE NOTICE 'pgvector initialized: %', (SELECT extversion FROM pg_extension WHERE extname = 'vector');
END $$;
