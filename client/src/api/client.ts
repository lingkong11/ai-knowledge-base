import type {
    ChatReply,
    ErrorDto,
    SearchRequest,
    SearchResponse,
    AgentCallRequest,
    ReActCallResult,
    AgentCheckpoint,
    PendingApproval,
    AgentApproveRequest,
    EvalReport,
    RerankComparison,
} from './types';

/** 规范化 API 路径：确保单一前导斜杠、无尾随斜杠。无 DOM/fetch 依赖，便于 node 单测。 */
export function joinApiPath(base: string, path: string): string {
    const left = base.trim().replace(/^\/+/, '').replace(/\/+$/, '');
    const right = path.trim().replace(/^\/+/, '').replace(/\/+$/, '');
    return '/' + [left, right].filter(Boolean).join('/');
}

/** 构造 SSE 流式 URL；question 编码，保留 base 现有 query。 */
export function buildStreamUrl(base: string, question: string): string {
    const separator = base.includes('?') ? '&' : '?';
    return base + separator + 'question=' + encodeURIComponent(question);
}

const API_BASE = '/api';

async function parseJson<T>(response: Response): Promise<T> {
    const text = await response.text();
    const body = text ? JSON.parse(text) : null;
    if (!response.ok) {
        const message = body && typeof body === 'object' && 'error' in body
            ? String((body as ErrorDto).error)
            : `HTTP ${response.status}`;
        throw new Error(message || `HTTP ${response.status}`);
    }
    return body as T;
}

async function postJson<T>(path: string, payload: unknown): Promise<T> {
    const response = await fetch(joinApiPath(API_BASE, path), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
    });
    return parseJson<T>(response);
}

async function getJson<T>(path: string): Promise<T> {
    const response = await fetch(joinApiPath(API_BASE, path));
    return parseJson<T>(response);
}

/** 后端健康检查。 */
export function fetchHealth(): Promise<{ status: string }> {
    return getJson<{ status: string }>('/health');
}

/** 非流式问答：返回 answer / provider / usage。 */
export function chatOnce(question: string): Promise<ChatReply> {
    return postJson<ChatReply>('/chat', { question });
}

/** 混合检索：queryVector 由客户端传入（离线演示可用固定向量）。 */
export function search(request: SearchRequest): Promise<SearchResponse> {
    return postJson<SearchResponse>('/search', request);
}

export function agentCall(request: AgentCallRequest): Promise<ReActCallResult> {
    return postJson<ReActCallResult>('/agent/call', request);
}

/** 404 表示无 checkpoint / 无 pending，返回 null 交由调用方处理。 */
export async function agentCheckpoint(threadId: string): Promise<AgentCheckpoint | null> {
    const response = await fetch(joinApiPath(API_BASE, `/agent/checkpoint/${encodeURIComponent(threadId)}`));
    if (response.status === 404) {
        return null;
    }
    return parseJson<AgentCheckpoint>(response);
}

export async function agentPending(threadId: string): Promise<PendingApproval | null> {
    const response = await fetch(joinApiPath(API_BASE, `/agent/pending/${encodeURIComponent(threadId)}`));
    if (response.status === 404) {
        return null;
    }
    return parseJson<PendingApproval>(response);
}

export function agentApprove(request: AgentApproveRequest): Promise<ReActCallResult> {
    return postJson<ReActCallResult>('/agent/approve', request);
}

export function evalReport(): Promise<EvalReport> {
    return getJson<EvalReport>('/eval/report');
}

export function rerankReport(): Promise<RerankComparison> {
    return getJson<RerankComparison>('/eval/rerank-report');
}
