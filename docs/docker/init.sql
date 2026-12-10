-- KB-AI-000: pgvector 扩展与最小骨架表
-- 后续卡（KB-AI-002 起）在此追加 document_chunk 等业务表与索引

CREATE EXTENSION IF NOT EXISTS vector;

-- 骨架健康检查表（证明数据库与扩展可用）
CREATE TABLE IF NOT EXISTS kb_bootstrap (
    id SERIAL PRIMARY KEY,
    note TEXT NOT NULL DEFAULT 'kb-ai-000',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- KB-AI-002: 知识库文档与切片表
CREATE TABLE IF NOT EXISTS knowledge_base (
    id TEXT PRIMARY KEY,
    tenant_id TEXT NOT NULL,
    name TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    chunk_size INT NOT NULL DEFAULT 800,
    chunk_overlap INT NOT NULL DEFAULT 80,
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document (
    id TEXT PRIMARY KEY,
    tenant_id TEXT NOT NULL,
    kb_id TEXT NOT NULL,
    doc_type TEXT NOT NULL DEFAULT 'GENERAL',
    file_name TEXT NOT NULL,
    object_key TEXT,
    status TEXT NOT NULL DEFAULT 'PENDING',
    error TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS document_chunk (
    id BIGSERIAL PRIMARY KEY,
    doc_id TEXT NOT NULL,
    tenant_id TEXT NOT NULL,
    kb_id TEXT NOT NULL,
    doc_type TEXT NOT NULL DEFAULT 'GENERAL',
    chunk_index INT NOT NULL,
    title TEXT NOT NULL DEFAULT '',
    content TEXT NOT NULL,
    embedding vector(1024),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (doc_id, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_chunk_embedding ON document_chunk USING hnsw (embedding vector_cosine_ops);
CREATE INDEX IF NOT EXISTS idx_chunk_prefilter ON document_chunk (tenant_id, kb_id, doc_type);

-- KB-AI-003: BM25 全文检索列（simple 配置，中文按空格/标点切词）
ALTER TABLE document_chunk ADD COLUMN IF NOT EXISTS search_vector tsvector
    GENERATED ALWAYS AS (to_tsvector('simple', coalesce(title, '') || ' ' || coalesce(content, ''))) STORED;
CREATE INDEX IF NOT EXISTS idx_chunk_tsvector ON document_chunk USING gin (search_vector);
