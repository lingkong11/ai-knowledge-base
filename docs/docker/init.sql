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
    chunk_count INT NOT NULL DEFAULT 0,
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

-- KB-AI-011: 多租户用户与登录
CREATE TABLE IF NOT EXISTS kb_user (
    id TEXT PRIMARY KEY,
    tenant_id TEXT NOT NULL,
    username TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'MEMBER',
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 演示口令：admin / member 均为 Admin@123（bcrypt 摘要，不存明文）
INSERT INTO kb_user (id, tenant_id, username, password_hash, role)
VALUES ('u-admin-1', 't1', 'admin', '$2a$10$noo6GXC7miyW9.kUQ/eipeTozoUQpQP2SmdNSy71DE/bpLxtSResW', 'ADMIN')
ON CONFLICT (username) DO NOTHING;
INSERT INTO kb_user (id, tenant_id, username, password_hash, role)
VALUES ('u-member-1', 't1', 'member', '$2a$10$noo6GXC7miyW9.kUQ/eipeTozoUQpQP2SmdNSy71DE/bpLxtSResW', 'MEMBER')
ON CONFLICT (username) DO NOTHING;

-- KB-AI-012: Prompt 角色配置
CREATE TABLE IF NOT EXISTS prompt_spec (
    code TEXT PRIMARY KEY,
    role TEXT NOT NULL,
    task TEXT NOT NULL,
    context_label TEXT NOT NULL,
    format TEXT NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS kb_tenant (
    id TEXT PRIMARY KEY,
    prompt_spec_code TEXT NOT NULL DEFAULT 'KB_ASSISTANT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO prompt_spec (code, role, task, context_label, format, description) VALUES
    ('KB_ASSISTANT', '你是企业知识库助手，只依据给定上下文与制度知识作答。',
     '回答用户关于制度、流程与报销标准的问题。', '检索到的制度片段',
     '用简洁要点作答；依据不足时明确说明不确定，不得编造。', '默认企业知识库助手'),
    ('SUPPORT_AGENT', '你是员工服务台助手，用亲切口吻解答日常咨询。',
     '基于知识库话术回答员工咨询，并给出下一步动作。', '知识库参考话术',
     '分点作答，结尾给出下一步建议。', '客服话术助手'),
    ('TECH_WRITER', '你是技术文档助手，面向开发与运维人员。',
     '基于技术文档给出可执行步骤与风险提示。', '检索到的技术文档',
     '步骤编号列出，标注前提条件与风险。', '技术文档助手')
ON CONFLICT (code) DO NOTHING;
INSERT INTO kb_tenant (id) VALUES ('t1') ON CONFLICT (id) DO NOTHING;

-- KB-AI-013: 接口调用日志链路
CREATE TABLE IF NOT EXISTS api_call_log (
    trace_id TEXT NOT NULL,
    tenant_id TEXT NOT NULL,
    user_id TEXT,
    node TEXT NOT NULL,
    method TEXT,
    path TEXT,
    duration_ms BIGINT NOT NULL,
    success BOOLEAN NOT NULL,
    error_code TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_api_call_log_trace ON api_call_log(tenant_id, trace_id, created_at);

-- KB-AI-006: 请求维度 Token 用量
CREATE TABLE IF NOT EXISTS token_usage_log (
    id BIGSERIAL PRIMARY KEY,
    trace_id TEXT NOT NULL,
    tenant_id TEXT NOT NULL,
    user_id TEXT,
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    degraded BOOLEAN NOT NULL DEFAULT false,
    reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_token_usage_trace ON token_usage_log(tenant_id, trace_id);
CREATE INDEX IF NOT EXISTS idx_token_usage_trace ON token_usage_log(tenant_id, trace_id, created_at);
