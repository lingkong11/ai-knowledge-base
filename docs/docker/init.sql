-- KB-AI-000: pgvector 扩展与最小骨架表
-- 后续卡（KB-AI-002 起）在此追加 document_chunk 等业务表与索引

CREATE EXTENSION IF NOT EXISTS vector;

-- 骨架健康检查表（证明数据库与扩展可用）
CREATE TABLE IF NOT EXISTS kb_bootstrap (
    id SERIAL PRIMARY KEY,
    note TEXT NOT NULL DEFAULT 'kb-ai-000',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
